# Required implementation checklist

All tasks are pending. Package folders and Maven modules are not evidence of completed functionality.

## Services and data

- [ ] Gateway: routing, token checks, correlation IDs.
- [ ] Auth: registration, login, PBKDF2 password hashing, token issuing; PostgreSQL.
- [ ] Catalog: books, authors, categories, search; PostgreSQL.
- [ ] Inventory: stock levels and reservations; MySQL.
- [ ] Order: carts and orders; PostgreSQL; synchronous Inventory and simulated Payment calls.
- [ ] Keep services and their databases separate.

## Required behavior and client

- [ ] JavaFX catalogue grid with covers, search, filters.
- [ ] Cart, checkout, order history.
- [ ] Admin: add/edit books, update stock, view all orders with status.
- [ ] Reserve stock, request simulated payment, confirm only on success.
- [ ] Release the reservation on failure.
- [ ] Display clear errors when a service is unavailable.

## Testing

- [ ] Write Order rule unit tests before implementation: empty cart, out of stock, payment refused.
- [ ] Express Order's expectations of Inventory as WireMock stubs.
- [ ] Verify those contracts against the real Inventory service.
- [ ] Repository tests using Testcontainers for each database.
- [ ] Composed-stack E2E test: register, buy two books through the Gateway, verify stock decreased.

## Docker, CI/CD, deployment, releases

- [ ] Docker images and Docker Compose for the complete stack.
- [ ] Workflow per service with path filters: every push builds and tests changed services.
- [ ] E2E job starts the stack with `docker compose up --wait` and tests through the Gateway.
- [ ] On main: push images to GHCR and deploy to the demo machine using an SSH action.
- [ ] Deployment runs `docker compose pull` and `docker compose up -d`.
- [ ] Check every service's `/health` endpoint and roll back to the previous image tag if one fails.
- [ ] On version tags: build and push every service image to GHCR with the version tag.
- [ ] Attach JavaFX client installers and `docker-compose.yml` to the GitHub Release.

## Apply the lectures during implementation

- [ ] Separate responsibilities; use focused interfaces and constructor injection where appropriate.
- [ ] Respect SOLID, high cohesion, low coupling, KISS, and YAGNI.
- [ ] Use taught patterns only when justified by required behavior.
- [ ] Keep UML consistent with the implemented system.
- [ ] Introduce no unexplained framework or unrequired technology without first resolving the source restriction.
