# Online Bookstore

An online bookstore built as Java microservices with a JavaFX client. Customers browse the catalogue, fill a cart and check out; an order is confirmed only if Inventory reserves the stock and the simulated payment succeeds. Administrators manage books, stock and orders in the same client.

## Services

| Service | Port | Database | Role |
| --- | --- | --- | --- |
| Gateway | 8080 | none | Single entry point: routing, token check, correlation IDs |
| Auth | 8083 | PostgreSQL | Registration, login, PBKDF2 password hashing, tokens |
| Catalog | 8081 | PostgreSQL | Books, authors, categories, search |
| Inventory | 8082 | MySQL | Stock levels and reservations |
| Order | 8084 | PostgreSQL | Carts, orders, checkout, simulated payment |

The JavaFX client talks only to the Gateway.

## Run the latest release

1. From the [latest release](https://github.com/younesselhachimi/Online-BookStore/releases/latest), download `docker-compose.yml` and `default.env.example` into one folder.
2. Rename `default.env.example` to `.env` and choose your own passwords.
3. Start the stack: `docker compose up --wait`
4. Install the client for your system (`.msi`, `.dmg` or `.deb`) and open **Online Bookstore**.

## Run from source

Requires JDK 17, Maven and Docker.

```powershell
Copy-Item .env.example .env
mvn package -DskipTests
docker compose up --build --wait
mvn -pl bookstore-client javafx:run
```

A new database starts with a demo catalogue of 14 books with covers and stock. To start again from scratch: `docker compose down --volumes`.

## Accounts

Register a customer in the client. To make an account an administrator, run this while the stack is running, then sign in again:

```powershell
.\scripts\make-admin.ps1 -Email you@example.com
```

## Tests

| Command | Runs |
| --- | --- |
| `mvn test` | Unit tests, no Docker needed |
| `mvn verify` | Unit, repository (Testcontainers), contract and integration tests; Docker must be running |

The purchase scenario (register, buy two books, check stock) runs against the running stack; see [docs/test-plan.md](docs/test-plan.md) for the command and the full test list.

## CI/CD

- One GitHub Actions workflow per service, triggered only when that service changes.
- An E2E workflow starts the whole stack with `docker compose up --wait` and runs the purchase scenario through the Gateway.
- Every push to `main` publishes the service images to GitHub Container Registry. Deployment over SSH, with health checks and rollback, runs once a demo machine is configured.
- A version tag such as `v1.0.0` publishes versioned images and a GitHub Release with the client installers and `docker-compose.yml`.

## Documentation

| Document | Content |
| --- | --- |
| [docs/api/public.md](docs/api/public.md) | Public API through the Gateway |
| [docs/design-decisions.md](docs/design-decisions.md) | Key design decisions, including checkout failure rules |
| [docs/solid-review.md](docs/solid-review.md) | SOLID principles and design patterns in the code |
| [docs/test-plan.md](docs/test-plan.md) | How to run every kind of test, and the latest results |
| [docs/creation-log.md](docs/creation-log.md) | Step-by-step record of how the project was built |

## Technologies

Java 17, Maven, JavaFX, PostgreSQL, MySQL, Gson, JUnit 5, Mockito, WireMock, Testcontainers, Docker Compose, GitHub Actions, GitHub Container Registry.
