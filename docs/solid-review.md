# SOLID and design patterns review

Each principle and pattern below is claimed only where the code shows it, together with the problem it solves.

## SOLID principles

| Principle | Where in the code | Problem it solves |
| --- | --- | --- |
| Single Responsibility | Order keeps rules in the model (`Order`, `Cart`), coordination in services (`CheckoutService`, `CartService`, `OrderQueryService`), SQL in repositories and HTTP in handlers. The Order API splits identity (`IdentityHeaders`), error mapping (`ApiError`) and JSON (`JsonExchange`). Client screens split View, Controller and view models (`CartViewModel`, `OrderViewModel`, `CheckoutOutcome`). | A change to SQL, HTTP or screen layout touches one class and cannot break the checkout rules. |
| Open/Closed | `CheckoutService` depends on `CatalogClient`, `InventoryClient` and `PaymentClient`. Production passes `Http*Client` adapters, tests pass fakes, and a real payment provider would be a new `PaymentClient`. A new Order route is a new `JsonHandler` subclass. | New implementations are added without editing the checkout rules or the request pipeline. |
| Liskov Substitution | The fakes and the SQL repositories honour the same contracts: `Optional.empty()` for a missing cart, newest-first history, copies instead of shared objects (`InMemoryOrderRepository`). Every client reports a definite answer or throws only `ServiceUnavailableException` when the result is uncertain. | `CheckoutService` treats any implementation the same way, so tests with fakes prove the production behaviour. |
| Interface Segregation | `StockRepository` and `ReservationRepository`; `CartRepository` and `OrderRepository`; `CatalogClient` with one method. In the client, `CartClient`, `OrderClient` and `StockClient`, even though `OrderApi` implements two of them. | Each class depends only on the operations it calls; the cart screen cannot place orders and the stock screen cannot touch carts. |
| Dependency Inversion | Services and controllers receive interfaces through their constructors. `OrderApplication`, `InventoryApplication` and `BookstoreApplication` are the only places that create concrete classes. | Storage, transport and test doubles are chosen in one place; no service creates its own database or HTTP client. |

## Patterns used

| Pattern | Code | Problem it solves |
| --- | --- | --- |
| Facade | `CheckoutService.checkout(customerId)` | Hides the sequence of Catalog, repository, Inventory and Payment calls behind one operation used by `OrderHandler`. |
| Adapter | `HttpCatalogClient`, `HttpInventoryClient`, `HttpPaymentClient`; `PostgreSqlCartRepository`, `PostgreSqlOrderRepository`, `MySqlInventoryRepository`; `MadPriceAdapter` in the client | Translate HTTP and SQL into the interfaces the services expect, so remote JSON shapes and tables stay out of the domain. |
| Template Method | `JsonHandler.handle()` is final and calls the abstract `route()` | Every Order handler gets the same error format and correlation ID; no handler can forget error handling. |
| Observer | `CartViewModel` properties bound by the cart and checkout screens; `BackgroundRunner.busyProperty()` bound by buttons | Totals and button states update when data changes, without manual refresh code. |
| Strategy | `OrdersController` receives an `OrderSource` (`history` or `allOrders`) | One controller serves the customer and admin order lists instead of two near-identical classes. |
| Builder | `Author.Builder` and `Book.Builder` in Catalog | Authors have optional details and books are built before their database ID exists; the builder validates both steps. |
| Abstract Factory | `CatalogRepositoryFactory` and `PostgresCatalogRepositoryFactory` | Creates the author, category and book repositories over one connection. Only one family exists, see the problems below. |

Techniques used alongside them: a composition root per application, the order ID as idempotency key for every remote call, records as data transfer objects at the HTTP boundary, status changes only through guarded `mark*` methods, and immutable value objects such as `OrderLine` and `CartItem`.

## Problems found during the review

| Problem | Where | Principle | Proposed fix |
| --- | --- | --- | --- |
| `PaymentHandler` repeats JSON reading, correlation IDs and error responses that `JsonHandler` already provides | `order-service` API | DRY, Single Responsibility | Make `PaymentHandler` extend `JsonHandler`; its 12 tests protect the change. |
| `CatalogController` and `AdminBooksController` each keep their own background-request code, while `BackgroundRunner` does the same | JavaFX client | DRY | Use `BackgroundRunner` in both controllers. |
| `CatalogRepositoryFactory` has a single implementation | Catalog | YAGNI | Keep it only if a second storage family is planned; otherwise create the repositories in `CatalogApplication`. |
| `TokenService` has a second constructor that guesses the refresh repository with `instanceof`, and `issueToken` is used only by tests | Auth | Single Responsibility, KISS | Keep one explicit constructor and test through the session operations used in production. |
| The client recognises stock and payment failures from the text of `failureReason` | Order and client | Open/Closed, coupling | Add a `failureCode` to `OrderResponse` and use it in `CheckoutOutcome`. |
| `AuthorResponse` and `CategoryResponse` build display labels in `toString()` | JavaFX client | Single Responsibility | Move the admin labels into the views with converters, as done for the customer filters. |
