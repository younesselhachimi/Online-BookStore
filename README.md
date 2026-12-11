# Online Bookstore

We will build an online bookstore as a set of microservices with a JavaFX shopping client. Customers browse and search the catalogue, add books to a cart and place orders; the order is confirmed only if the inventory service can reserve the stock and the (simulated) payment succeeds. Staff use an admin screen in the same client to add books and follow orders. This project introduces the basic shape of a microservices system: separate services and databases, an API gateway, and synchronous calls between services.

## Services

- **Gateway:** routing, token check, correlation IDs.
- **Auth service:** user registration and login, password hashing (PBKDF2), token issuing — PostgreSQL.
- **Catalog service:** books, authors, categories, search — PostgreSQL.
- **Inventory service:** stock levels and reservations — MySQL.
- **Order service:** carts and orders; calls Inventory and a simulated Payment endpoint — PostgreSQL.

## Catalog database scripts

The scripts in `catalog-service/src/main/resources/db/` are manual PostgreSQL
scripts. They are not configured to run automatically at application startup.

For a new, empty Catalog database, run the following from the repository root,
replacing `catalog_user` and `catalog_db` with your PostgreSQL user and database:

```powershell
psql -U catalog_user -d catalog_db -v ON_ERROR_STOP=1 --single-transaction -f catalog-service/src/main/resources/db/schema.sql
```

`schema.sql` creates tables and generated IDs without deleting existing data.
It is an initial setup script, not a script to rerun on existing tables.

To deliberately erase a development Catalog database, run `reset-dev.sql`
manually, then run the setup command above again. The reset deletes all Catalog
records and removes identity sequences; recreation starts the ID generators over.
Never run it during normal startup or against production.

```powershell
psql -U catalog_user -d catalog_db -v ON_ERROR_STOP=1 --single-transaction -f catalog-service/src/main/resources/db/reset-dev.sql
```

All current database definitions are in `schema.sql`; no migration scripts are
needed for the initial setup. Authors have no birthplace column. Once a database
contains records, use explicit migration SQL for structure changes so existing
author and book data are preserved.

## Author creation

An author needs a name. Birth date and nationality are optional even when the
name already exists. Catalog normalizes name whitespace before validating it
and looks up existing names without regard to case.

- **New name.** Catalog creates the author and returns the generated ID.
- **Exactly one eligible record.** Catalog reuses it when the name, birth
  date, and nationality match and the author has no books. Two missing values
  for the same field count as equal under this rule.
- **Several eligible records.** Catalog returns all eligible authors so the
  caller can choose by ID.
- **Same name with zero eligible records.** Catalog returns the same-name
  candidates. If the caller confirms that this is a different person, Catalog
  checks again and creates a new author if there is still no eligible record.

The [author creation log](docs/author-creation-log.md) summarizes the outcomes
in one table.

## Key features

- JavaFX client: catalogue grid with covers, search and filters, cart, checkout, order history.
- Admin screens: add/edit books, update stock, view all orders with status.
- Order flow: reserve stock → simulated payment → confirm, or release the reservation on failure.
- Clear error handling in the client when a service is unavailable.

## Test-Driven Development

- Order rules specified by unit tests first (empty cart, out-of-stock item, payment refused).
- Contract tests: the Order service’s expectations of the Inventory API are written as WireMock stubs and verified against the real Inventory service.
- Catalog author repository tests run against a dedicated local PostgreSQL test database.
- Testcontainers is planned for database integration tests across the project.
- End-to-end scenario on the composed stack: register, buy two books, check stock decreased.

## CI/CD and Docker — GitHub Actions

**Trigger and deployment:** `on: push` — every push builds and tests the changed services and runs the end-to-end tests on the composed stack. On `main`, a deploy job pushes the images to GitHub Container Registry, connects to the demo machine with an SSH action, runs `docker compose pull && docker compose up -d`, and checks every `/health` endpoint, rolling back to the previous tag if one fails.

- Workflow per service (path filters), so only changed services are rebuilt and tested.
- End-to-end job: `docker compose up --wait` starts the whole stack in the runner, then the end-to-end tests run against the gateway.
- Images: on version tags, each service image is built and pushed to GitHub Container Registry with the version tag.
- Release: the JavaFX client installers and the `docker-compose.yml` are attached to the GitHub Release so anyone can run the full system.

## Tools and technologies

| Purpose | Tools and technologies |
|---|---|
| Programming | Java 17 |
| Build | Maven |
| Desktop client | JavaFX |
| Databases | PostgreSQL, MySQL |
| Authentication | PBKDF2, tokens |
| Architecture | Microservices, API Gateway, synchronous service calls |
| Unit testing | JUnit, Mockito |
| JSON | Gson |
| Contract testing | WireMock |
| Database integration testing | Testcontainers |
| Containers | Docker, Docker Compose |
| CI/CD | GitHub Actions |
| Container registry | GitHub Container Registry (GHCR) |
| Deployment | SSH |
