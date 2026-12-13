param(
    [Parameter(Mandatory = $true)]
    [string]$Email
)

Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    $sql = "UPDATE users SET role = 'ADMIN' WHERE lower(email) = lower(:'email');"
    $result = $sql | docker compose exec -T auth-db psql -U auth -d bookstore_auth -v ON_ERROR_STOP=1 -v "email=$Email"
    if ($LASTEXITCODE -ne 0) {
        Write-Error "Could not reach the Auth database. Start the stack with: docker compose up --wait"
        exit 1
    }
    if ("$result" -match "UPDATE 1") {
        Write-Host "$Email is now an administrator. Sign out of the app and sign in again."
    } else {
        Write-Error "No account uses $Email. Register it in the app first, then run this script again."
        exit 1
    }
} finally {
    Pop-Location
}
