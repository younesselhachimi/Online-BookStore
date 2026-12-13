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

| Area | Tools |
| --- | --- |
| Language and build | ![Java 17](https://img.shields.io/badge/Java_17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white) ![Maven](https://img.shields.io/badge/Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white) ![Gson](https://img.shields.io/badge/Gson-4285F4?style=for-the-badge&logo=google&logoColor=white) |
| Desktop client | ![JavaFX](https://img.shields.io/badge/JavaFX-007396?style=for-the-badge&logo=openjdk&logoColor=white) |
| Databases | ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-4169E1?style=for-the-badge&logo=postgresql&logoColor=white) ![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=for-the-badge&logo=mysql&logoColor=white) |
| Testing | ![JUnit 5](https://img.shields.io/badge/JUnit_5-25A162?style=for-the-badge&logo=junit5&logoColor=white) ![Mockito](https://img.shields.io/badge/Mockito-78A641?style=for-the-badge) ![WireMock](https://img.shields.io/badge/WireMock-1D1D1D?style=for-the-badge) ![Testcontainers](https://img.shields.io/badge/Testcontainers-291A3F?style=for-the-badge) |
| Containers and CI/CD | ![Docker Compose](https://img.shields.io/badge/Docker_Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white) ![GitHub Actions](https://img.shields.io/badge/GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions&logoColor=white) ![GitHub Container Registry](https://img.shields.io/badge/GitHub_Container_Registry-181717?style=for-the-badge&logo=github&logoColor=white) |
