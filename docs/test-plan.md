# Test plan

This document lists how every kind of test is run, what it needs, what it proves, and what is still unverified. The results below come from a full local run on 13 December 2026 and from GitHub Actions on commit `c7e260d`.

## Prerequisites

| Need | Used by |
| --- | --- |
| JDK 17 and Maven 3.9 | Every test |
| Docker running | Integration, contract and E2E tests (Testcontainers starts PostgreSQL and MySQL), and the Compose stack |
| `.env` copied from `.env.example`, with your own passwords | The Compose stack only |
| Free ports 8080 to 8084 on `127.0.0.1` | The Compose stack only |

## Commands

| Level | Command | Needs Docker |
| --- | --- | --- |
| Unit tests, all modules | `mvn test` | No |
| Unit tests, one module | `mvn -pl order-service test` | No |
| Unit, integration and contract tests, all modules | `mvn verify` | Yes |
| One module with its integration tests | `mvn -pl inventory-service -am verify` | Yes |
| Order consumer contract only | `mvn -pl order-service test "-Dtest=InventoryConsumerContractTest"` | No |
| Inventory provider contract only | `mvn -pl inventory-service verify "-Dit.test=InventoryProviderContractIT" "-Dtest=none" "-Dsurefire.failIfNoSpecifiedTests=false"` | Yes |
| Package the services for Docker | `mvn package -DskipTests` | No |
| Start the full stack | `docker compose up --build --wait` | Yes |
| Purchase E2E against the running stack | `mvn -pl e2e-tests -am verify "-Dit.test=RegisterAndBuyBooksIT" "-DE2E_GATEWAY_URL=http://localhost:8080" "-Dtest=none" "-Dsurefire.failIfNoSpecifiedTests=false" "-Dfailsafe.failIfNoSpecifiedTests=false"` | Yes |
| Stop the stack and delete its data | `docker compose down --volumes` | Yes |

Maven runs classes ending in `Test` during `mvn test` (Surefire) and classes ending in `IT` during `mvn verify` (Failsafe). `RegisterAndBuyBooksIT` is skipped unless `E2E_GATEWAY_URL` is set, so `mvn verify` stays green without a running stack.

## Results

| Module | Unit tests | Integration and contract tests | Result |
| --- | --- | --- | --- |
| api-gateway | 94 | 0 | Pass |
| auth-service | 64 | 32 | Pass |
| catalog-service | 86 | 132 | Pass |
| inventory-service | 8 | 29 | Pass |
| order-service | 173 | 20 | Pass |
| bookstore-client | 181 | 0 | Pass |
| e2e-tests | 0 | 6 (`GatewayAuthRefreshIT`) | Pass |
| **Total** | **606** | **219** | **Pass** |

| Scenario against the Compose stack | Result |
| --- | --- |
| `docker compose up --build --wait` | All nine services healthy |
| `RegisterAndBuyBooksIT`, 2 tests | Pass, twice in a row on the same databases |

## What each level proves

| Level | Examples | Proves |
| --- | --- | --- |
| Unit | `OrderTest`, `CheckoutServiceTest`, `CartViewModelTest`, `GatewaySecurityTest` | Rules and coordination with fakes: status transitions, checkout outcomes, uncertain failures, routing and access checks, view models. |
| Repository integration | `PostgreSqlOrderRepositoryIT`, `InventoryRepositoryIT`, `AuthRepositoryIT` | SQL works on real PostgreSQL and MySQL in containers, including constraints and the guarded stock update. |
| HTTP integration | `OrderApplicationIT`, `CatalogApiIT`, `AuthApiIT` | Each service starts with its real database and answers its documented routes and errors. |
| Contract | `InventoryConsumerContractTest`, `InventoryProviderContractIT` | One set of files in `contracts/inventory-api/` describes what Order expects; Order's client understands it and the real Inventory answers it. |
| End to end | `GatewayAuthRefreshIT`, `RegisterAndBuyBooksIT` | Real services behind the Gateway: token renewal, and the required purchase with order confirmation and stock decrease. |

## Continuous integration

| Workflow | Runs when | Checks |
| --- | --- | --- |
| BookStore CI/CD | Every push and pull request | `mvn verify` on all modules |
| Auth, Catalog, Gateway, Order, Inventory CI | Their own folder changes (Order and Inventory also on `contracts/`) | That module's tests and its Docker image |
| JavaFX Client CI | `bookstore-client/` changes | Client tests and packaging |
| E2E purchase | Every push to `main` and every pull request | Starts the full stack and runs `RegisterAndBuyBooksIT` |

## Manual JavaFX checks

Start the stack, then run `mvn -pl bookstore-client javafx:run`. These checks have not been done yet.

| # | Account | Steps | Expected |
| --- | --- | --- | --- |
| 1 | Customer | Register, log in, select a book, set Quantity, Add to cart | "Added. You have N in your cart." |
| 2 | Customer | My cart: change a quantity, remove a line | Lines and total update at once |
| 3 | Customer | Checkout with stock available | Green "Order #N confirmed" with total and payment reference; cart empty |
| 4 | Customer | Checkout with more copies than in stock | "Not enough stock", not charged, cart kept |
| 5 | Customer | Set `PAYMENT_REFUSE_ABOVE_CENTIMES` low, restart Order, check out | "Payment refused", not charged, stock released |
| 6 | Customer | Stop Inventory (`docker compose stop inventory`), check out | Orange "not confirmed yet" or "could not be completed", never a success |
| 7 | Customer | My orders | Every order with its status, books, total and details |
| 8 | Admin | Stock: select a book, save a new count | New on hand and available shown |
| 9 | Admin | Stock: save a count below the copies held by an open order | "Rejected" message |
| 10 | Admin | All orders | Orders of every customer, with a Customer column |
| 11 | Any | Double-click "Place order" | Only one order is created |

## Not verified yet

| Item | Why |
| --- | --- |
| The manual JavaFX checks above | Not run against the stack yet. |
| Deployment, health check and rollback | Not built yet. |
| A checkout slower than the Gateway's 5-second timeout | The client then reports that the result is unknown while Order may still finish; not tested. |
| One red Gateway CI run on commit `35d68fa` | It stopped before any test ran and could not be reproduced locally, even with an empty Maven cache; the full build of the same commit passed. |
