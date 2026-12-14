# Bookstore creation log

This log records how the Online Bookstore was built, one part of the system at a time: what each part does, the main classes, the important decisions and how it was tested.

For the principles and patterns behind the code, see [solid-review.md](solid-review.md). For the test commands and latest results, see [test-plan.md](test-plan.md).

## Contents

1. [Overview](#1-overview)
2. [Catalog](#2-catalog)
3. [Auth](#3-auth)
4. [Gateway](#4-gateway)
5. [Inventory](#5-inventory)
6. [Order](#6-order)
7. [JavaFX client](#7-javafx-client)
8. [Docker, E2E tests and CI](#8-docker-e2e-tests-and-ci)
9. [Demo data and admin accounts](#9-demo-data-and-admin-accounts)
10. [Deployment and releases](#10-deployment-and-releases)
11. [Progress overview](#11-progress-overview)

<br>

## 1. Overview

```text
JavaFX client ──► Gateway ──► Auth      ──► PostgreSQL
                          ├─► Catalog   ──► PostgreSQL
                          ├─► Inventory ──► MySQL
                          └─► Order     ──► PostgreSQL
                                 ├─► Catalog (prices)
                                 ├─► Inventory (reserve, confirm, release)
                                 └─► simulated Payment
```

| Part | Built by | Port | Database |
| --- | --- | --- | --- |
| Catalog | Youness | 8081 | PostgreSQL |
| Auth | Youness | 8083 | PostgreSQL |
| Gateway | Youness | 8080 | none |
| Inventory | Adam | 8082 | MySQL |
| Order | Adam | 8084 | PostgreSQL |
| JavaFX client | Youness (login, catalogue, admin books), Adam (cart, checkout, orders, stock) | — | — |

Every service is a plain Java 17 application using the JDK's `HttpServer` and `HttpClient`, with Gson for JSON. Each service owns its database; services talk to each other only over HTTP.

<br>

## 2. Catalog

Catalog stores books, authors and categories, and answers searches.

```text
GET /books?authorId=27 → CatalogHandler → BookService → PostgresBookRepository → PostgreSQL
                                                    ↓
                                     BookResponse → Gson → JSON
```

### Author creation

Two authors can share a name, so creating an author is not a simple insert.

| Situation | What Catalog does |
| --- | --- |
| Name is blank or birth date is in the future | Rejects the request before querying the database. |
| No author has this name | Creates the author. |
| Exactly one author has the same details and no books | Reuses that author. |
| Several authors qualify for reuse | Returns them so the admin chooses by ID. |
| Same-name authors exist but none qualify | Returns the candidates. If the admin confirms a different person, Catalog checks again and creates a new author. |

`PostgresAuthorRepository.resolveAuthor()` runs the lookup, the book check and the possible insert in **one transaction** with the `authors` and `books` tables locked. If two admins submit the same new author at once, the second request waits, then sees the committed author and can reuse it instead of creating a duplicate. Any error rolls the transaction back.

### Books and search

| Method | What it does |
| --- | --- |
| `findById(id)` | Joins books, authors and categories to build one `Book`; returns `null` when unknown. |
| `search(title, authorId, categoryId)` | Applies every supplied filter together. The title matches anywhere, ignoring case; `%`, `_` and `!` in the input are escaped. |
| `add(...)` / `update(book)` | Insert or update one book; both share `bindBookFields()`. |

`Author.Builder` and `Book.Builder` build the domain objects: `validate()` checks the data before PostgreSQL generates an ID, and `build()` also requires the ID.

### Repositories and wiring

`CatalogRepositoryFactory` (Abstract Factory) creates the book, author and category repositories for one storage backend; `PostgresCatalogRepositoryFactory` is the PostgreSQL implementation. `CatalogApplication` asks the factory for the repositories and injects them into the services through their constructors, so the services depend only on repository interfaces and tests can pass Mockito doubles.

### HTTP API and errors

| Route | Result |
| --- | --- |
| `GET /health` | `200`, or `503` when PostgreSQL cannot be reached |
| `GET /books` with optional `title`, `authorId`, `categoryId` | `200` with a JSON array, `[]` when nothing matches |
| `GET /books/{id}` | `200` with one book, `404 BOOK_NOT_FOUND` when unknown |
| `GET /authors`, `GET /categories` | Lists for the client's filters |
| `POST /admin/books`, `PUT /admin/books/{id}` | Create or edit a book (admin) |
| `POST /admin/authors`, `POST /admin/categories` | Create an author (with the reuse rules above) or a category (admin) |

Invalid filters or IDs give `400`, unknown routes `404`, wrong methods `405`. Every error has the same body: `code`, `message` and `correlationId`. The correlation ID is taken from `X-Correlation-Id` when valid, otherwise generated, and is logged with server errors. SQL failures become `503 SERVICE_UNAVAILABLE` and other failures `500 INTERNAL_ERROR`, without exposing internal details. A duplicate category name gives `409 CONFLICT`.

### Tests

| Kind | Classes |
| --- | --- |
| Unit | `AuthorTest`, `BookTest`, `CategoryTest`, `AuthorServiceTest`, `BookServiceTest`, `CatalogErrorsTest` |
| Repository (PostgreSQL Testcontainer) | `PostgresAuthorRepositoryIT`, `PostgresBookRepositoryIT` |
| HTTP integration | `CatalogApiIT`, `AdminBookApiIT`, `AdminLookupApiIT` |

`CatalogTestDatabase` starts one PostgreSQL container, applies the schema and empties the tables before each test, so tests never touch a developer's database.

<br>

## 3. Auth

Auth registers customers, checks passwords and issues tokens.

```text
Register → AuthService → PasswordHasher (PBKDF2) → UserRepository
Login    → AuthService → verify password → TokenService → token pair
Validate → TokenService → stored session → current user and role
```

### Passwords

| Rule | Value |
| --- | --- |
| Algorithm | `PBKDF2WithHmacSHA256` from the JDK |
| Iterations | 600,000 |
| Salt | 16 random bytes, new for every password |
| Output | 256 bits |
| Password length at registration | 15 to 128 characters, not trimmed |

`PasswordHash` stores the algorithm, iterations, salt and hash, and prints as `PasswordHash[REDACTED]`. Verification reuses the stored salt and parameters. Registration has no role parameter, so every new account is a `CUSTOMER`. Login gives the same message, "Invalid email or password", for an unknown email and a wrong password.

### Tokens

| Token | Lifetime | Storage |
| --- | --- | --- |
| Access token | 30 minutes | 32 random bytes sent to the client; only the SHA-256 hash is stored |
| Refresh token | 7 days from login | Same; each refresh replaces both tokens |

Tokens from one login form a **family**. Using a refresh token consumes it; using an already consumed one is treated as theft and revokes the whole family, including its access tokens. `PostgresRefreshTokenRepository.rotate()` locks the login row with `SELECT … FOR UPDATE` so two refreshes cannot both succeed. Validation always reads the user's current role from the database.

### HTTP API

| Request | Result |
| --- | --- |
| `POST /auth/register` | `201` with the user ID; `409 CONFLICT` for a used email |
| `POST /auth/login` | `200` with access and refresh tokens, deadlines, user ID and role |
| `POST /auth/refresh` | `200` with a new token pair; `401` for a reused or expired token |
| `POST /auth/logout` | `204`; revokes the login, and repeating it is safe |
| `POST /internal/auth/validate` | `200` with the verified identity, or `401`; used only by the Gateway |

### Tests

`AuthModelTest`, `Pbkdf2PasswordHasherTest`, `AuthServiceTest`, `TokenServiceTest` and `RefreshTokenServiceTest` run without a database, using in-memory repositories and a fixed clock so expiry is tested without waiting. `AuthRepositoryIT` and `AuthApiIT` run against PostgreSQL in a Testcontainer.

<br>

## 4. Gateway

The Gateway is the client's only entry point. It routes requests, checks tokens and passes a correlation ID to every service.

| Path | Goes to | Access |
| --- | --- | --- |
| `GET /books`, `/books/{id}`, `/authors`, `/categories` | Catalog | Public |
| `/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Auth | Public |
| `/cart`, `/cart/items`, `/cart/items/{id}`, `/orders`, `/orders/{id}` | Order | Signed-in user |
| `/admin/books`, `/admin/authors`, `/admin/categories` | Catalog | ADMIN |
| `/admin/orders` | Order | ADMIN |
| `/admin/stock/{id}` | Inventory | ADMIN |
| `/internal/...` | not routed | `404` |

For a protected route the Gateway asks Auth to validate the Bearer token, refuses with `401` or `403`, and forwards only its own verified `X-User-Id` and `X-User-Role` headers; headers sent by the client are never copied. An ID such as `abc` or `007` is rejected with `400` before forwarding. If a service cannot be reached, the Gateway answers `503 SERVICE_UNAVAILABLE` itself.

`GatewayHandlerTest`, `GatewaySecurityTest`, `GatewayInventoryTest` and `GatewayOrderTest` start the real Gateway against small stub services, so they run without Docker.

<br>

## 5. Inventory

Inventory tracks the copies of each book and holds copies for an order during checkout.

### Stock and reservations

| Class | Content |
| --- | --- |
| `StockItem` | `bookId`, `onHand`, `held`; `available()` is `onHand - held` |
| `StockRequest` | One line of a reservation: book and quantity |
| `Reservation` | Order ID, lines and status `HELD`, `CONFIRMED` or `RELEASED`; confirm and release work only from `HELD` |

| Step for a book with 5 copies | onHand | held | available |
| --- | --- | --- | --- |
| Start | 5 | 0 | 5 |
| Reserve 2 | 5 | 2 | 3 |
| Confirm | 3 | 0 | 3 |
| Or release instead | 5 | 0 | 5 |

`InventoryService` validates the input and uses two small interfaces, `StockRepository` and `ReservationRepository`. `MySqlInventoryRepository` implements both, so a reservation and its stock change share one transaction.

### MySQL and the guarded update

```sql
UPDATE stock SET held = held + ?
WHERE book_id = ? AND on_hand - held >= ?
```

The row changes only if enough copies are available, and MySQL locks it during the update. When two orders race for the last copy, the second one changes zero rows and gets `OUT_OF_STOCK`. A reservation holds every line or none: one short line rolls back the whole transaction. Confirm and release change the status only `WHERE status = 'HELD'`, then adjust the stock. The schema repeats the rules as `CHECK (held >= 0)` and `CHECK (on_hand >= held)`.

### HTTP API

| Route | Result |
| --- | --- |
| `GET /admin/stock/{bookId}` | `{bookId, onHand, available}` (admin) |
| `PUT /admin/stock/{bookId}` with `{onHand}` | Creates or updates the stock row, keeping held copies (admin) |
| `POST /internal/reservations` | `{orderId, status: "HELD"}` |
| `PUT /internal/reservations/{orderId}/confirm` or `/release` | `CONFIRMED` or `RELEASED` |
| `GET /health` | `200`, or `503` when MySQL cannot be reached |

| Error | Status and code |
| --- | --- |
| Missing admin role | `403 FORBIDDEN` |
| Unknown book or reservation | `404 STOCK_NOT_FOUND`, `404 RESERVATION_NOT_FOUND` |
| Not enough copies | `409 OUT_OF_STOCK` |
| Second reservation for the same order | `409 DUPLICATE_ID` |
| Confirm or release a reservation that is not held | `409 CONFLICT` |
| Invalid input | `400 INVALID_INPUT` |

### Tests

`InventoryServiceTest` uses an in-memory repository. `InventoryRepositoryIT` runs 14 tests against MySQL 8 in a Testcontainer, including `twoOrdersCannotReserveLastCopy`, where two threads race for the last copy and exactly one wins. `InventoryContractIT` checks the HTTP API, and `InventoryProviderContractIT` verifies the shared contracts (see [section 6](#contracts-with-inventory)).

<br>

## 6. Order

Order holds carts and orders, and runs checkout across Catalog, Inventory and Payment.

### Carts and orders

| Class | Content and rules |
| --- | --- |
| `Cart`, `CartItem` | One cart per customer; a book appears once, lines keep their order; quantities are positive. No prices are stored in the cart. |
| `OrderLine` | Snapshot of title and unit price taken from Catalog at checkout, so the history stays correct if Catalog changes later. |
| `Order` | ID, customer, lines, status, payment reference, failure reason and failure code. |
| `OrderStatus` | `PENDING`, `RESERVED`, `CONFIRMED`, `FAILED`, `OUTCOME_UNKNOWN` |
| `FailureCode` | `OUT_OF_STOCK`, `PAYMENT_REFUSED` |

| Transition | Allowed from | To |
| --- | --- | --- |
| `markReserved()` | `PENDING` | `RESERVED` |
| `markConfirmed(reference)` | `RESERVED`, `OUTCOME_UNKNOWN` | `CONFIRMED` |
| `markFailed(code, reason)` | `PENDING`, `RESERVED`, `OUTCOME_UNKNOWN` | `FAILED` |
| `markOutcomeUnknown()` | `PENDING`, `RESERVED` | `OUTCOME_UNKNOWN` |

`CONFIRMED` and `FAILED` are final. Any other move throws `InvalidTransitionException`, so an order cannot be confirmed without a reservation and a payment reference.

### Services and persistence

| Class | Responsibility |
| --- | --- |
| `CartService` | Get, add, update and remove cart lines; checks with Catalog that a book exists before adding it. |
| `OrderQueryService` | Own history, one order (owner or admin only; another customer's order looks like a missing one), all orders for admins. |
| `PostgreSqlCartRepository` | Saves a cart in one transaction with the cart row locked, so two saves for the same customer cannot mix lines. |
| `PostgreSqlOrderRepository` | `nextId()` from a sequence, `create()` in one transaction, `updateStatus()`, and history queries rebuilt with `Order.restore()`. |

The schema repeats the rules: `CONFIRMED` needs a payment reference, and `FAILED` needs a failure reason and a failure code.

### Checkout

`CheckoutService.checkout(customerId)` is the single operation behind `POST /orders` (Facade). It saves the order status after every step, so the database always shows how far a checkout got.

| Step | What happens |
| --- | --- |
| 1 | An empty or missing cart gives `EmptyCartException`. A customer with an unfinished order gets `CheckoutInProgressException`. |
| 2 | Lines are priced with Catalog's current titles and prices, never values from the client. |
| 3 | The order is created as `PENDING` with an ID from `nextId()`. |
| 4 | Inventory reserves the stock. A shortage makes the order `FAILED` with `OUT_OF_STOCK`, and payment is never called. |
| 5 | Payment is requested. A refusal releases the stock and makes the order `FAILED` with `PAYMENT_REFUSED`. |
| 6 | Inventory confirms the stock, the order becomes `CONFIRMED` with its payment reference, and the cart is deleted. |

**Uncertain failures.** Order, Inventory and Payment have separate databases, so checkout cannot be one transaction. When a service cannot be reached or does not answer in time, the client adapters throw `ServiceUnavailableException` and the order becomes `OUTCOME_UNKNOWN`: a timeout is never treated as a refusal, because the other side may have done the work. Payment is never repeated after an unknown result. The order ID is the key for every remote call, so a retry cannot reserve or charge twice. The full rules are in [design-decisions.md](design-decisions.md#checkout-failure-rules).

Checkout was written test first, in separate Red and Green commits:

| Commit | Step | Result |
| --- | --- | --- |
| `388249f` | Red: interfaces, fakes, 9 tests; `checkout()` only throws | 3 failures, 6 errors |
| `57ce8c3` | Green: `CheckoutService` | 9 of 9 pass |
| `26068dc` | Uncertain failures: 8 more tests first, then the code | Red: 5 of 8 fail; Green: 17 of 17 |

`CheckoutServiceTest` uses fakes for the repositories and clients. The payment and inventory fakes record their calls, so the tests can prove that payment never happens after a shortage and is never repeated after a timeout.

### HTTP clients

Each client is an Adapter that turns an HTTP answer into what its interface promises. `JsonHttp` holds the shared request, timeout and error code.

| Client | Call | Result |
| --- | --- | --- |
| `HttpCatalogClient` | `GET /books/{id}` | The book, or empty for `404` |
| `HttpInventoryClient` | Reserve, confirm, release | `RESERVED`, or `OUT_OF_STOCK` for the stock error codes |
| `HttpPaymentClient` | `POST /internal/payments` | `APPROVED` with a reference, or `REFUSED` |

Timeouts, broken connections, unexpected statuses and unreadable answers all become `ServiceUnavailableException`. The clients were built test first against WireMock.

### Simulated payment

`SimulatedPaymentService` approves amounts up to a configurable limit with reference `PAY-{orderId}` and refuses larger ones. The first answer for each order ID is kept with `ConcurrentHashMap.computeIfAbsent`, so the same order always gets the same answer, even when two requests arrive together. `PaymentHandler` exposes it on `POST /internal/payments`.

### Order HTTP API

| Request | Success | Errors |
| --- | --- | --- |
| `GET /cart` | `200` with the cart | |
| `POST /cart/items` `{bookId, quantity}` | `200` with the cart | `400`, `404 BOOK_NOT_FOUND`, `503` |
| `PUT /cart/items/{bookId}` `{quantity}` | `200` with the cart | `400` |
| `DELETE /cart/items/{bookId}` | `200` with the cart | |
| `POST /orders` | `201` for `CONFIRMED` or `FAILED`, `202` for `OUTCOME_UNKNOWN` | `409 EMPTY_CART`, `409 CHECKOUT_IN_PROGRESS`, `503` |
| `GET /orders`, `GET /orders/{id}` | `200` | `404 ORDER_NOT_FOUND` |
| `GET /admin/orders` | `200` for an admin | `403 FORBIDDEN` |

The customer always comes from the Gateway's identity headers, never from the request body; a missing or invalid identity gives `401`. Every handler extends `JsonHandler`, whose final `handle()` runs the route and turns any exception into the shared error body (Template Method). `IdentityHeaders`, `ApiError` and `JsonExchange` each handle one concern.

`OrderApplication` is the composition root: it reads `OrderConfig` (port 8084, service addresses, payment limit, timeout), creates every concrete class and serves `/cart`, `/orders`, `/admin/orders`, `/internal/payments` and `/health`. It uses 16 threads, because a checkout calls Payment on the same server and would wait for itself forever with a single thread.

### Contracts with Inventory

Seven WireMock files in `contracts/inventory-api/mappings/` describe what Order expects from Inventory: a request, the expected answer, and the stock that must exist first.

| Test | Side | Proves |
| --- | --- | --- |
| `InventoryConsumerContractTest` | Order | The real `HttpInventoryClient` understands every answer in the files. |
| `InventoryProviderContractIT` | Inventory | The real Inventory with MySQL returns exactly those answers. |

If Inventory changes an answer, the provider test fails; if the client changes what it expects, the consumer test fails.

<br>

## 7. JavaFX client

The client talks only to the Gateway and never to a database. Each screen has a View that owns the controls and a Controller that reacts to actions, and every request runs in the background so the window never freezes.

### Foundation

| Class | Responsibility |
| --- | --- |
| `BookstoreApplication` | Composition root: creates the Gateway client, the APIs, the session and the navigator. The Gateway address comes from `BOOKSTORE_GATEWAY_URL` (default `http://localhost:8080`). |
| `GatewayClient` | Sends every request: JSON, Bearer token, timeouts, and errors as `GatewayException` with status, code and correlation ID. |
| `ClientSession` | Keeps the current login in memory. Each sign-in or sign-out starts a new generation, so a late answer from an old login cannot affect a new one. |
| `SessionTokens` | Renews the access token before it expires or after one `401`, one refresh at a time, for the login that started the request. |
| `Navigator` | Switches screens inside one window of fixed size and loads the stylesheet. |

### Screens

| Screen | Built by | What it does |
| --- | --- | --- |
| Login and registration | Youness | Signs in or registers; passwords need 15 characters. |
| Catalogue | Youness | Book table with search, author and category filters, a details dialog and a large cover. |
| Customer menu | Adam | Quantity, Add to cart, My cart and My orders above the catalogue. |
| Cart | Adam | Lines with prices and totals; change a quantity or remove a line. |
| Checkout | Adam | Summary and Place order; shows the result in green, orange or red. |
| My orders, All orders | Adam | One view for both: status, books, total and payment reference or failure reason. |
| Manage books | Youness | Create and edit books, add authors and categories. |
| Stock | Adam | Select a book, see on-hand, available and held copies, save a new count. |

### Key classes

| Class | Responsibility |
| --- | --- |
| `CatalogApi`, `OrderApi`, `InventoryApi` | Focused interfaces (`CatalogClient`, `CartClient`, `OrderClient`, `StockClient`) over `GatewayClient`; each controller sees only what it needs. |
| `CartViewModel` | Observable lines, total, item count and availability. The cart and checkout screens bind their labels and buttons to it (Observer). |
| `CheckoutOutcome` | Turns an order or an error into a title and message, using the order's failure code. An unfinished order is never shown as a success, and an uncertain result sends the customer to the order history instead of promising that nothing happened. |
| `BackgroundRunner` | Runs a request off the JavaFX thread and exposes a busy property; buttons are disabled while it runs, so a double click cannot place two orders. |
| `ErrorMessages` | Short messages with the correlation ID, without technical details. |
| `MadPriceAdapter` | Converts a price typed in MAD into whole centimes, rejecting fractions of a centime (Adapter over `BigDecimal`). |
| `CoverView` | Shows a book cover from a web address or a packaged resource, keeps up to 200 loaded covers and preloads the covers of the listed books. |

### Tests

The client tests use a small local HTTP server instead of the Gateway: `GatewayClientTest`, `AuthApiTest`, `CatalogApiTest`, `OrderApiTest`, `InventoryApiTest` and `SessionTokensTest` check the requests sent and the answers read. `CartViewModelTest`, `CheckoutOutcomeTest`, `OrderViewModelTest`, `ErrorMessagesTest`, `MadPriceAdapterTest`, `BookInputTest` and `CoverLocationTest` check the logic without a window. The screens themselves are checked by hand.

<br>

## 8. Docker, E2E tests and CI

### Docker Compose

Every service has a `Dockerfile` beside its `pom.xml` that copies the packaged jar and its libraries. `compose.yaml` starts the five services and their four databases, each with its own volume and health check; services start only once their database is healthy, and the Gateway starts last. Passwords come from `.env`, created from `.env.example`. `docker compose up --build --wait` brings all nine containers to healthy.

### Purchase E2E test

`RegisterAndBuyBooksIT` runs the brief's required scenario against the running stack:

1. Two new books are created, with 5 and 3 copies in stock.
2. A new customer registers and logs in through the Gateway.
3. The customer adds 2 copies of the first book and 1 of the second, and checks out.
4. The order is `CONFIRMED` with a payment reference, appears in the history, and the cart is empty.
5. Stock went from 5 to 3 and from 3 to 2.

A second test checks that `/internal/...` routes answer `404` through the Gateway. Each run uses new names, so the test can run again without cleaning the databases. `GatewayAuthRefreshIT` also checks token renewal across real Auth, Gateway and Catalog services.

### Continuous integration

| Workflow | Runs when | What it does |
| --- | --- | --- |
| One per service: Auth, Catalog, Gateway, Order, Inventory, client | That service changes (Order and Inventory also when `contracts/` changes) | Tests the module and builds its image |
| BookStore CI/CD | Every push | Tests all modules; on `main` and version tags publishes the images |
| E2E purchase | Every push to `main` and every pull request | Starts the whole stack with `docker compose up --wait` and runs the purchase scenario |
| Deploy | After CI and E2E pass on `main` | Deploys over SSH when a demo machine is configured |
| Release | Version tags such as `v1.0.0` | Builds the installers and publishes the GitHub Release |

<br>

## 9. Demo data and admin accounts

### Demo catalogue

A new database starts with 6 categories, 14 authors and 14 well-known books, each with an Open Library cover checked against its ISBN, plus stock for every book (Harry Potter has none, to show the out-of-stock path). The seed files are `catalog-service/.../db/demo-data.sql` and `inventory-service/.../db/demo-stock.sql`; Compose runs them only when a database volume is created, so existing data is never overwritten. Fixed IDs keep Inventory's stock matched to Catalog's books, and new books continue from ID 15.

Running the purchase test against the local stack adds test books with random names; `docker compose down --volumes` resets the databases to the demo catalogue.

### Admin accounts

No API creates an administrator. `scripts/make-admin.ps1 -Email <address>` promotes an account that is already registered, passing the email to PostgreSQL as a quoted variable so it cannot change the SQL. The user signs in again to get the admin screens. Passwords are stored only as hashes and cannot be read back; a forgotten local password is handled by deleting the account and registering again.

### Client improvements

The first full run of the client led to these fixes:

| Problem | Fix |
| --- | --- |
| IDs and birth dates in the customer filters | The filters show names only; the admin forms keep the details to tell same-named authors apart. |
| Unclear quantity control in the cart | Labelled "Copies of the selected book" and disabled until a line is selected. |
| Dated look | One stylesheet, `styles/bookstore.css`: light background, rounded tables, indigo main buttons, larger headings. |
| Window size changing on every screen | One size at start (1200×780, minimum 960×640), kept across screens; the login form is a centred card. |
| Small and slow covers | Covers up to 240×340, kept in memory and preloaded in the background. |

<br>

## 10. Deployment and releases

### Deployment

Every push to `main` publishes the five service images to GitHub Container Registry, tagged with the commit ID. After both the full build and the E2E test pass, `deploy.yml` connects to the demo machine over SSH and runs `scripts/deploy.sh`: it pulls the images, starts them with `compose.deploy.yaml`, checks every service's health and the Gateway, and rolls back to the previous version if one fails.

There is no demo machine yet, so the workflow checks the SSH secrets first and records "deployment skipped" instead of failing. Adding the four secrets turns the real deployment on.

### Releases

A version tag such as `v1.0.0` runs `release.yml`:

| Job | Produces |
| --- | --- |
| Installers | Windows `.msi`, macOS `.dmg` and Linux `.deb`, built with `jpackage`; each includes its own Java runtime |
| Compose file | A self-contained `docker-compose.yml` from `scripts/release_compose.py`: release images instead of builds, only the Gateway published, and the SQL setup embedded |
| Release | The GitHub Release with all files and short instructions |

The same tag also publishes every image with the version tag. `Launcher` starts the client from the installer, because JavaFX does not start when the installer's main class extends `Application`.

The first `v1.0.0` run failed only on Windows, because WiX could not be installed through Chocolatey; the workflow now downloads WiX's official binaries. The second run published [v1.0.0](https://github.com/younesselhachimi/Online-BookStore/releases/tag/v1.0.0). GitHub does not allow file names starting with a dot, so `.env.example` appears there as `default.env.example`.

<br>

## 11. Progress overview

| Area | Built by | State |
| --- | --- | --- |
| Catalog: books, authors, categories, search, admin writes | Youness | Done |
| Auth: registration, login, PBKDF2, access and refresh tokens | Youness | Done |
| Gateway: routing, token checks, correlation IDs | Youness | Done |
| Inventory: stock, reservations, MySQL, HTTP API | Adam | Done |
| Order: carts, orders, checkout with uncertain failures, simulated payment | Adam | Done, test first |
| Contracts between Order and Inventory | Adam | Done, verified on both sides |
| JavaFX: login, catalogue, covers, admin books, token renewal | Youness | Done |
| JavaFX: cart, checkout, order history, admin stock and orders | Adam | Done |
| Docker Compose, purchase E2E test, per-service CI | Team | Done, green locally and in CI |
| Demo catalogue, admin script, client look | Adam | Done |
| Image publishing, SSH deployment with rollback | Youness | Implemented; skipped until a demo machine exists |
| Versioned images and GitHub Release with installers | Adam | Done, `v1.0.0` published |
| SOLID and patterns review, README, documentation | Adam | Done |
| UML diagrams: use cases and class diagrams | Adam | Done, in `docs/uml/` |
| Catalogue cover grid | Youness | Done |
