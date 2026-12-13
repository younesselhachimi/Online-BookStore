#!/usr/bin/env bash
# Deploy a published Bookstore version to the demo machine and roll back if it
# is unhealthy.
#
# Usage
#   deploy.sh deploy <commit-sha>   deploy that verified, published version
#   deploy.sh rollback              restore the previously deployed version
#   deploy.sh status                show the current and previous versions
#   deploy.sh check                 verify the health of the current version
#
# Exit codes
#   0   success
#   1   deployment failed; the previous version was restored (or none existed)
#   2   deployment and rollback both failed: manual intervention required
#   3   refused: another deployment is running, or the version is older
#  64   usage error
#
# Layout on the demo machine (DEPLOY_ROOT, default /opt/bookstore)
#   repo.git/          bare clone of the GitHub repository (fetched on each deploy)
#   releases/<sha>/    files of each deployed version (compose files, schemas)
#   shared/.env        passwords, IMAGE_OWNER, optional GATEWAY_PUBLIC_PORT (not in Git)
#   state/current      SHA of the running version
#   state/previous     SHA of the version before it
#   state/lock/        present while a deployment runs
#
# This script never modifies the folder it is started from. GitHub Actions
# streams it from the verified commit over SSH (bash -s); it can also be run
# from any clone: bash scripts/deploy.sh deploy <sha>.
#
# One-time setup on the demo machine
#   sudo mkdir -p /opt/bookstore/shared && sudo chown "$USER" -R /opt/bookstore
#   git clone --bare https://github.com/younesselhachimi/online-bookstore.git /opt/bookstore/repo.git
#   cp .env.example /opt/bookstore/shared/.env    # then set passwords and IMAGE_OWNER
#   docker login ghcr.io -u <github-user>         # only if the GHCR packages are private
#                                                 # (token with read:packages)
set -euo pipefail

DEPLOY_ROOT="${DEPLOY_ROOT:-/opt/bookstore}"
REPO="$DEPLOY_ROOT/repo.git"
RELEASES="$DEPLOY_ROOT/releases"
SHARED_ENV="$DEPLOY_ROOT/shared/.env"
STATE="$DEPLOY_ROOT/state"
LOCK="$STATE/lock"
PROJECT="${COMPOSE_PROJECT:-bookstore}"     # fixed name: volumes survive every version
HEALTH_TIMEOUT="${HEALTH_TIMEOUT:-240}"      # seconds
KEEP_RELEASES="${KEEP_RELEASES:-4}"
APP_SERVICES=(auth catalog inventory order gateway)

log() { printf '[deploy %s] %s\n' "$(date -u +%H:%M:%S)" "$*" >&2; }

# ---------- state, lock ----------------------------------------------------

read_state() { [[ -f "$STATE/$1" ]] && cat "$STATE/$1" || true; }

write_state() {                       # atomic: write a temporary file, then rename
  printf '%s\n' "$2" > "$STATE/$1.tmp" && mv -f "$STATE/$1.tmp" "$STATE/$1"
}

acquire_lock() {
  mkdir -p "$STATE" || return 1
  if ! mkdir "$LOCK" 2>/dev/null; then
    log "Another deployment is running (lock: $LOCK, owner: $(cat "$LOCK/pid" 2>/dev/null || echo unknown))."
    log "If no deployment is running, remove $LOCK manually."
    exit 3
  fi
  echo "$$" > "$LOCK/pid"
  trap 'rm -rf "$LOCK"' EXIT
}

# ---------- releases -------------------------------------------------------

require_sha() {
  [[ "$1" =~ ^[0-9a-f]{40}$ ]] || { log "Expected a full 40-character commit SHA, got '$1'."; exit 64; }
}

fetch_repository() {
  [[ -d "$REPO" ]] || { log "Missing bare repository $REPO (see one-time setup)."; return 1; }
  git --git-dir "$REPO" fetch --quiet --prune origin '+refs/heads/*:refs/heads/*' \
    || { log "git fetch failed."; return 1; }
}

# Extract the files of one version into releases/<sha>/ (once; reused later).
prepare_release() {
  local sha="$1" dir="$RELEASES/$1" tmp
  if [[ -f "$dir/.complete" ]]; then return 0; fi
  git --git-dir "$REPO" cat-file -e "$sha^{commit}" 2>/dev/null \
    || { log "Commit $sha is not in the repository."; return 1; }
  git --git-dir "$REPO" cat-file -e "$sha:compose.deploy.yaml" 2>/dev/null \
    || { log "Commit $sha has no compose.deploy.yaml: it predates deployment support."; return 1; }
  mkdir -p "$RELEASES" || return 1
  tmp="$(mktemp -d "$RELEASES/.extract.XXXXXX")" || return 1
  if ! git --git-dir "$REPO" archive "$sha" | tar -x -C "$tmp" --exclude=lectures_labs --exclude=docs; then
    rm -rf "$tmp"; log "Could not extract $sha."; return 1
  fi
  touch "$tmp/.complete" && rm -rf "$dir" && mv "$tmp" "$dir" \
    || { rm -rf "$tmp"; log "Could not store release $sha."; return 1; }
}

prune_releases() {                    # keep current, previous and the newest few
  local keep_current keep_previous dir name count=0
  keep_current="$(read_state current)"; keep_previous="$(read_state previous)"
  [[ -d "$RELEASES" ]] || return 0
  for dir in $(ls -1dt "$RELEASES"/*/ 2>/dev/null); do
    name="$(basename "$dir")"; count=$((count + 1))
    [[ "$name" == "$keep_current" || "$name" == "$keep_previous" ]] && continue
    (( count > KEEP_RELEASES )) && rm -rf "$dir"
  done
  return 0
}

# ---------- compose --------------------------------------------------------

compose() {                           # compose <sha> <compose arguments...>
  local sha="$1"; shift
  IMAGE_TAG="$sha" docker compose -p "$PROJECT" \
    --project-directory "$RELEASES/$sha" --env-file "$SHARED_ENV" \
    -f "$RELEASES/$sha/compose.yaml" -f "$RELEASES/$sha/compose.deploy.yaml" "$@"
}

# Every step propagates its failure explicitly: functions used in conditions
# do not stop on errors under set -e.
start_version() {
  local sha="$1"
  log "Starting $sha"
  [[ -f "$SHARED_ENV" ]] || { log "Missing $SHARED_ENV."; return 1; }
  prepare_release "$sha"                         || return 1
  compose "$sha" config --quiet                  || { log "Invalid merged Compose configuration."; return 1; }
  compose "$sha" pull "${APP_SERVICES[@]}"       || { log "Image pull failed (registry login on this machine?)."; return 1; }
  compose "$sha" up -d --no-build --remove-orphans || { log "docker compose up failed."; return 1; }
}

# Gateway's public port, as actually published by Docker (not guessed from .env).
gateway_port() {
  local mapping
  mapping="$(compose "$1" port gateway 8080 2>/dev/null | head -n 1)" || return 1
  [[ -n "$mapping" ]] || return 1
  printf '%s\n' "${mapping##*:}"
}

# All services (databases included) must be healthy through their Compose
# health checks, then Gateway must answer on its public port.
verify_health() {
  local sha="$1" deadline=$((SECONDS + HEALTH_TIMEOUT)) services service id state port last=""
  services="$(compose "$sha" config --services)" || { log "Could not list services."; return 1; }
  log "Waiting up to ${HEALTH_TIMEOUT}s for: $(echo $services)"
  while (( SECONDS < deadline )); do
    last=""
    for service in $services; do
      id="$(compose "$sha" ps -q "$service" 2>/dev/null || true)"
      if [[ -z "$id" ]]; then state="missing"; else
        state="$(docker inspect --format '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$id" 2>/dev/null || echo unknown)"
      fi
      if [[ "$state" != healthy && "$state" != running ]]; then last="$service=$state"; break; fi
    done
    if [[ -z "$last" ]]; then
      if port="$(gateway_port "$sha")" \
         && curl --fail --silent --max-time 3 "http://127.0.0.1:$port/health" > /dev/null; then
        log "All services healthy; Gateway answers on port $port."
        return 0
      fi
      last="gateway public port"
    fi
    sleep 5
  done
  log "Health check timed out. Not ready: $last"
  compose "$sha" ps >&2 || true
  return 1
}

# Returns 0 if the version is running and healthy again.
restore() {
  local sha="$1"
  log "ROLLBACK to $sha"
  start_version "$sha" || return 1
  verify_health "$sha" || return 1
  log "Rollback succeeded: $sha is running and healthy."
}

# ---------- commands -------------------------------------------------------

cmd_deploy() {
  local new="$1" current
  require_sha "$new"
  acquire_lock
  current="$(read_state current)"

  fetch_repository || exit 1
  if [[ -n "$current" && "$new" != "$current" ]] \
     && git --git-dir "$REPO" merge-base --is-ancestor "$new" "$current" 2>/dev/null \
     && [[ "${ALLOW_OLDER:-0}" != 1 ]]; then
    log "Refusing to deploy $new: it is older than the running $current. Use 'rollback' or ALLOW_OLDER=1."
    exit 3
  fi

  if [[ "$new" == "$current" ]]; then
    log "$new is already the current version; checking its health."
    if verify_health "$new"; then return 0; fi
    log "Current version is unhealthy; restarting it."
    if start_version "$new" && verify_health "$new"; then return 0; fi
    log "Current version could not be made healthy. Manual intervention required."
    exit 2
  fi

  log "Current: ${current:-none}   Requested: $new"
  if start_version "$new" && verify_health "$new"; then
    [[ -n "$current" ]] && write_state previous "$current"
    write_state current "$new"             # recorded only after everything is healthy
    log "Deployment of $new succeeded."
    prune_releases
    return 0
  fi

  log "Deployment of $new FAILED."
  if [[ -z "$current" ]]; then
    log "This was the first deployment: there is no previous version to restore."
    exit 1
  fi
  if restore "$current"; then
    log "The previous version $current is running. Deployment still reported as failed."
    exit 1
  fi
  log "ROLLBACK FAILED: $current is not healthy either. Manual intervention required."
  exit 2
}

cmd_rollback() {
  local current previous
  acquire_lock
  current="$(read_state current)"; previous="$(read_state previous)"
  [[ -n "$previous" ]] || { log "No previous version recorded."; exit 1; }
  fetch_repository || true                 # releases/<sha> may already exist locally
  if restore "$previous"; then
    write_state previous "$current"
    write_state current "$previous"
    return 0
  fi
  log "ROLLBACK FAILED: $previous is not healthy. Manual intervention required."
  exit 2
}

cmd_check() {
  local current
  current="$(read_state current)"
  [[ -n "$current" ]] || { log "Nothing deployed yet."; exit 1; }
  verify_health "$current" || exit 1
}

case "${1:-}" in
  deploy)   cmd_deploy "${2:?Usage: deploy.sh deploy <commit-sha>}" ;;
  rollback) cmd_rollback ;;
  status)   echo "current:  $(read_state current)"; echo "previous: $(read_state previous)" ;;
  check)    cmd_check ;;
  *)        echo "Usage: $0 {deploy <commit-sha>|rollback|status|check}" >&2; exit 64 ;;
esac
