# Online Bookstore — Development Tasks

This checklist breaks the project into individual implementation tasks. Each task identifies what to create or edit, what it should contain, why it belongs there, and what counts as completion.

## How to use this file

- Work in the real repository. Reuse an existing file instead of creating a duplicate.
- All boxes start unchecked: this document does not claim that the implementation is complete.
- Start with the ordinary Catalog models (tasks 8–10) while resolving infrastructure decisions in parallel.
- Follow the section order for the main implementation. Database/HTTP tasks depend on tasks 4–5; UI integration depends on the service APIs; E2E and deployment depend on a working stack.
- Within each service, `.../` means `src/main/java/com/bookstore/<service>/`. For the Gateway use `com.bookstore.gateway`; for the desktop client use `com.bookstore.client`. Test files belong under `src/test/java/` with matching packages. `resources/` means `src/main/resources/` unless stated otherwise.
- `*Test.java` means an isolated unit test. `*IT.java` means an integration test; explicitly configure Maven to run it.
- Filenames and package boundaries below are design proposals. Required behavior comes from `docs/Project_Java.pdf`; these filenames are not imposed by that PDF.
- Use concepts explained with code/examples in the supplied lectures and technologies explicitly required by the project. A one-line mention alone does not establish coverage. Maven, JUnit, Mockito, and Gson have lecture examples; JavaFX, databases, WireMock, Testcontainers, Docker/Compose, GitHub Actions/GHCR, and SSH are required by the brief.
- Keep Java 17 as the current build target. Resolve implementation APIs not explained in the sources before introducing them. Tasks 4–5 make those gaps explicit rather than assuming a framework.

## Foundation

### 01. Check the existing Maven modules

- [x] Completed

**Create or edit:** Root pom.xml; each module/pom.xml

**What it should contain:** Keep api-gateway, auth-service, catalog-service, inventory-service, order-service, bookstore-client, and e2e-tests. Target Java 17. Open the root project in VS Code. Edit existing files rather than duplicating them.

**Why:** Maven centralizes build configuration and avoids duplicated build commands. Modules identify service boundaries; they are not themselves design patterns.

**Done when:** All module paths resolve and the Java release setting is 17. Record whether Maven compilation has actually been run.

### 02. Record the required use cases

- [ ] Completed

**Create or edit:** docs/requirements.md

**What it should contain:** Describe customer browsing/search/filtering, cart, checkout, history; admin add/edit books, stock updates, and all-order status views. Give each use case inputs, expected result, and failure cases. Use docs/Project_Java.pdf as the requirement source.

**Why:** Requirements prevent accidental scope expansion and give tests observable acceptance criteria.

**Done when:** Every key feature in the PDF maps to at least one use case.

### 03. Define service ownership

- [ ] Completed

**Create or edit:** docs/architecture.md

**What it should contain:** Document the five backend applications, JavaFX client, service calls, and database ownership. Auth, Catalog, and Order use PostgreSQL; Inventory uses MySQL. A service accesses its own data.

**Why:** High cohesion and low coupling: direct cross-service database access would bypass the owning service and couple schemas.

**Done when:** Every entity and database operation has one owning service.

### 04. Resolve the HTTP implementation before adding dependencies

- [ ] Completed

**Create or edit:** docs/design-decisions.md: HTTP decision

**What it should contain:** List the operations needing an HTTP server/client: service APIs, Gateway forwarding, health endpoints, and client calls. Identify whether the required Java APIs or libraries are actually explained in the supplied lectures. If they are not, obtain clarification on permitted implementation APIs before selecting them. Continue ordinary model coding independently.

**Why:** The PDF requires service communication but does not specify its implementation library. Avoid silently introducing an unexplained framework.

**Done when:** The permitted server/client API and the source or explicit authorization supporting it are recorded. No arbitrary framework has been added.

### 05. Resolve database access before writing database implementations

- [ ] Completed

**Create or edit:** docs/design-decisions.md: persistence decision

**What it should contain:** Identify a permitted way to execute PostgreSQL/MySQL operations and manage transactions. Verify lecture coverage or resolve the missing implementation choice explicitly. Record required drivers when that choice is approved.

**Why:** Databases are required, but their names do not imply JPA or any other persistence API. A repository interface isolates this decision from business code.

**Done when:** An explicit persistence decision exists; business models remain ordinary Java classes.

### 06. Specify the APIs and failure meanings

- [ ] Completed

**Create or edit:** docs/api.md

**What it should contain:** For each service, specify request fields, response fields, authentication/authorization needs, error meanings, and the required /health operation. Include reservation reserve/confirm/release operations and simulated payment success/refusal. Define the token-validation interaction without assuming JWT.

**Why:** Contracts reduce mismatched assumptions. LSP requires implementations to honor agreed success and failure behavior, not merely matching method signatures.

**Done when:** Order and Inventory agree on the same contract; JavaFX and Gateway have documented operations to call.

### 07. Plan packages and test execution

- [x] Completed

**Create or edit:** Existing module source folders and pom.xml files

**What it should contain:** Keep model, repository, service, and api responsibilities distinct. Add further packages only where tasks below require them. Add JUnit when the first tests are written; configure Maven to run unit tests and later integration tests explicitly.

**Why:** SRP separates reasons to change; KISS avoids empty layers. Integration test filenames alone do not make Maven execute them.

**Done when:** A small real test can be executed with Maven, and integration-test execution has an explicit plan.

## Catalog

### 08. Implement Category

- [x] Completed

**Create or edit:** catalog-service/src/main/java/com/bookstore/catalog/model/Category.java

**What it should contain:** Define category identity and name, constructor, accessors, and validation preventing a blank name. Choose controlled mutability; keep identity unchanged.

**Why:** Encapsulation protects valid data. SRP keeps SQL, HTTP, and screen rendering out of a category.

**Done when:** Creating or renaming to an invalid name is rejected; valid names are retained.

### 09. Implement Author

- [x] Completed

**Create or edit:** catalog-service/.../model/Author.java

**What it should contain:** Define author identity and display name with constructor, accessors, and name validation. Use the same naming conventions as Category.

**Why:** Encapsulation and consistency avoid public mutable fields and duplicated validation at every caller.

**Done when:** Author data can be created/read and invalid names are rejected.

### 10. Implement Book

- [x] Completed

**Create or edit:** catalog-service/.../model/Book.java

**What it should contain:** Define identity, title, author/category associations, price, and cover reference needed by the required screens. Decide and document whether multiple authors/categories are supported. Validate required values and nonnegative prices. Choose monetary representation consistently; do not silently add a type outside the agreed learning scope.

**Why:** A cohesive model avoids parallel title/price/author lists and inconsistent state. Inventory quantities belong to Inventory.

**Done when:** A valid book represents the catalogue information the UI needs and protects its invariants.

### 11. Test catalogue model rules

- [x] Completed

**Create or edit:** catalog-service/src/test/java/com/bookstore/catalog/model/CategoryTest.java; AuthorTest.java; BookTest.java

**What it should contain:** Use JUnit to verify meaningful invalid inputs, valid updates, and protection of identity/collections where relevant. Do not test every trivial getter.

**Why:** Tests protect business invariants and support refactoring without mirroring implementation details.

**Done when:** The documented model rules have focused passing tests.

### 12. Define BookRepository

- [x] Completed

**Create or edit:** catalog-service/.../repository/BookRepository.java

**What it should contain:** Declare only storage operations needed for lookup, listing/search/filtering, and adding/editing books. Define unknown-ID and duplicate behavior. Keep SQL out of this interface.

**Why:** DIP lets catalogue use cases depend on an abstraction. ISP avoids one enormous repository for the whole bookstore.

**Done when:** CatalogService can be written against the interface without knowing PostgreSQL details.

### 13. Define AuthorRepository

- [x] Completed

**Create or edit:** catalog-service/.../repository/AuthorRepository.java

**What it should contain:** Declare author lookup and storage operations actually needed when adding/editing books. Define the identity and reuse rules.

**Why:** ISP keeps author-specific persistence cohesive instead of adding unrelated operations to BookRepository.

**Done when:** The required book use cases can resolve/store their authors through the interface.

### 14. Define CategoryRepository

- [x] Completed

**Create or edit:** catalog-service/.../repository/CategoryRepository.java

**What it should contain:** Declare category lookup/listing and necessary storage operations. Avoid generic CRUD methods that no use case needs.

**Why:** ISP and YAGNI keep the abstraction small and useful.

**Done when:** Book creation/editing and catalogue filtering can obtain the categories they require.

### 15. Implement catalogue use cases

- [x] Completed

**Create or edit:** catalog-service/.../service/CatalogService.java; exception/BookNotFoundException.java

**What it should contain:** Inject repository interfaces through the constructor. Implement add/edit/list/find/search/filter use cases. Coordinate model creation and repository calls. Keep transport and database commands outside this class.

**Why:** SRP separates use-case coordination from HTTP and SQL. DIP avoids constructing concrete repositories inside the service.

**Done when:** The use cases work with test doubles and report missing books consistently.

### 16. Test catalogue use cases

- [x] Completed

**Create or edit:** catalog-service/src/test/java/com/bookstore/catalog/service/CatalogServiceTest.java

**What it should contain:** Test add/edit results, unknown books, empty lists, search matches, and filters. Use Mockito where it simplifies isolation; do not require a database for these tests.

**Why:** Fast isolated tests reveal business behavior rather than infrastructure availability.

**Done when:** Required catalogue cases pass without starting a service or database.

### 17. Define catalogue request and response objects

- [ ] Completed

**Create or edit:** catalog-service/.../api/CreateBookRequest.java; UpdateBookRequest.java; BookResponse.java

**What it should contain:** Represent only the fields that each API operation accepts or returns. Map them explicitly to/from catalogue objects. Avoid leaking persistence internals.

**Why:** Separate data exchange from internal representation to reduce coupling between API consumers and model changes. DTO is an organizational choice, not a mandatory GoF pattern.

**Done when:** The documented API fields map consistently to catalogue operations.

### 18. Create the catalogue schema

- [ ] Completed

**Create or edit:** catalog-service/src/main/resources/db/schema.sql

**What it should contain:** Define books, authors, categories, and relationship tables matching the model decisions. Add primary keys, required constraints, relationships, and consistent price storage. Document how the schema is applied using the permitted approach.

**Why:** Database constraints reinforce integrity and prevent Java/schema mismatches. No migration framework is implied by this file.

**Done when:** The schema can be applied to the required PostgreSQL database.

### 19. Implement PostgreSQL catalogue repositories

- [ ] Completed

**Create or edit:** catalog-service/.../repository/PostgreSqlBookRepository.java; PostgreSqlAuthorRepository.java; PostgreSqlCategoryRepository.java

**What it should contain:** Implement the three repository interfaces using the resolved persistence API. Map associations correctly, manage resources, and keep multi-step writes consistent. Use parameterized database operations.

**Why:** DIP places implementation details behind interfaces. SRP keeps database concerns out of models/services. LSP requires the same repository contract.

**Done when:** Data can be saved, loaded, edited, searched, and filtered using PostgreSQL.

### 20. Test catalogue persistence

- [ ] Completed

**Create or edit:** catalog-service/src/test/java/com/bookstore/catalog/repository/PostgreSqlBookRepositoryIT.java; PostgreSqlAuthorRepositoryIT.java; PostgreSqlCategoryRepositoryIT.java

**What it should contain:** Use Testcontainers PostgreSQL with the real schema. Check round trips, associations, updates, constraints, and search/filter behavior. Configure Maven to execute these tests.

**Why:** Integration tests verify real database behavior that repository mocks cannot establish.

**Done when:** All three implementations are exercised against PostgreSQL and test data is isolated.

### 21. Expose and start Catalog

- [ ] Completed

**Create or edit:** catalog-service/.../api/CatalogHandler.java; CatalogApplication.java; src/main/resources/application.properties

**What it should contain:** Use the resolved HTTP API to translate requests, invoke CatalogService, and map responses/errors. Assemble concrete repositories and injected services in the application entry point. Read configuration outside business models.

**Why:** SRP separates transport and composition. Constructor injection applies DIP without requiring a dependency-injection framework.

**Done when:** Running Catalog can return database-backed books and process the documented catalogue operations.

## Inventory

### 22. Implement inventory models

- [ ] Completed

**Create or edit:** inventory-service/.../model/StockItem.java; Reservation.java; ReservationLine.java; ReservationStatus.java

**What it should contain:** Represent book references, physical stock/reserved quantities, reservation items, and valid lifecycle transitions. Define positive requested quantities and repeat confirm/release behavior. Do not copy catalogue entities into Inventory.

**Why:** Encapsulation protects stock invariants; references reduce coupling. A status enum with controlled methods is sufficient until behavior warrants separate State classes.

**Done when:** Invalid quantities/transitions are rejected and reservation behavior is documented.

### 23. Test reservation model rules

- [ ] Completed

**Create or edit:** inventory-service/src/test/java/com/bookstore/inventory/model/ReservationTest.java

**What it should contain:** Verify valid transitions, rejected transitions, positive quantities, and agreed repeat-call behavior.

**Why:** Tests make lifecycle contracts explicit and prevent inconsistent state changes.

**Done when:** Reservation rules pass independently of MySQL or HTTP.

### 24. Define InventoryRepository

- [ ] Completed

**Create or edit:** inventory-service/.../repository/InventoryRepository.java

**What it should contain:** Specify stock reads/updates and atomic multi-line reserve/confirm/release operations, including insufficient stock results. Keep the interface focused on inventory use cases.

**Why:** An atomic persistence boundary prevents partial reservations and overselling. DIP hides database mechanisms from services.

**Done when:** The contract states what happens when one requested item lacks stock and when requests repeat.

### 25. Implement stock operations

- [ ] Completed

**Create or edit:** inventory-service/.../service/StockService.java

**What it should contain:** Inject InventoryRepository. Implement required stock queries and admin quantity updates with documented validation and errors.

**Why:** SRP separates stock maintenance from reservation coordination and HTTP.

**Done when:** Valid stock updates are applied and invalid values are rejected.

### 26. Implement reservation operations

- [ ] Completed

**Create or edit:** inventory-service/.../service/ReservationService.java; exception/InsufficientStockException.java; ReservationNotFoundException.java

**What it should contain:** Inject InventoryRepository. Coordinate reserve/confirm/release operations according to the agreed lifecycle and atomicity contract.

**Why:** Focused services avoid a God class containing catalogue, checkout, and database logic.

**Done when:** Reservation outcomes and errors match the API contract.

### 27. Test inventory use cases

- [ ] Completed

**Create or edit:** inventory-service/src/test/java/com/bookstore/inventory/service/StockServiceTest.java; ReservationServiceTest.java

**What it should contain:** Verify stock updates, successful reserve/confirm/release, insufficient stock, unknown reservations, and defined repeat behavior using isolated collaborators.

**Why:** Unit tests protect rules without confusing them with database concurrency checks.

**Done when:** All documented inventory service cases pass without MySQL.

### 28. Implement MySQL inventory persistence

- [ ] Completed

**Create or edit:** inventory-service/src/main/resources/db/schema.sql; inventory-service/.../repository/MySqlInventoryRepository.java

**What it should contain:** Create stock/reservation tables and implement InventoryRepository using the resolved database API. Make reservation checks and writes transactional, with concurrency control. Define available stock consistently.

**Why:** Atomicity and concurrency control prevent overselling and partially applied multi-book reservations.

**Done when:** A failed multi-book reservation leaves all stock unchanged; concurrent reservations cannot consume the same availability twice.

### 29. Test MySQL inventory behavior

- [ ] Completed

**Create or edit:** inventory-service/src/test/java/com/bookstore/inventory/repository/MySqlInventoryRepositoryIT.java

**What it should contain:** Use Testcontainers MySQL. Test multi-line rollback, reserve/confirm/release effects, repeat behavior, and a competing-reservations scenario against actual database operations.

**Why:** Concurrency correctness needs real database integration tests, not only mocked success cases.

**Done when:** Stock invariants hold under both failures and concurrent requests.

### 30. Expose and start Inventory

- [ ] Completed

**Create or edit:** inventory-service/.../api/StockHandler.java; ReservationHandler.java; ReserveStockRequest.java; ReservationResponse.java; UpdateStockRequest.java; InventoryApplication.java; resources/application.properties

**What it should contain:** Implement the agreed requests/responses with the resolved HTTP API. Connect repositories and services in the entry point. Enforce admin access on stock changes.

**Why:** SRP keeps API parsing separate from stock rules. Authorization must cover privileged operations, not only visible buttons.

**Done when:** Documented inventory operations work against MySQL and return consistent failures.

## Auth

### 31. Implement authentication models

- [ ] Completed

**Create or edit:** auth-service/.../model/User.java; Role.java; AuthToken.java

**What it should contain:** Represent user identity, login identifier, password-hash data, customer/admin role, and server-stored token information. Define expiry/validity rules before implementation. Do not store plaintext passwords in User.

**Why:** Encapsulation separates confidential storage from public API responses. Server-stored tokens satisfy the token requirement without assuming JWT.

**Done when:** Models cover registration/login and token validation without exposing raw passwords.

### 32. Define password hashing abstraction

- [ ] Completed

**Create or edit:** auth-service/.../security/PasswordHasher.java

**What it should contain:** Define hash and password-match operations. Specify the stored representation needed to preserve salt and hashing parameters.

**Why:** ISP gives AuthService only the hashing behavior it needs; DIP isolates cryptographic details.

**Done when:** The interface supports registration hashing and login verification.

### 33. Implement PBKDF2 password hashing

- [ ] Completed

**Create or edit:** auth-service/.../security/Pbkdf2PasswordHasher.java

**What it should contain:** Use the permitted cryptographic API to perform the required PBKDF2 hashing with a fresh salt and stored parameters. Resolve any API outside the sources before introducing it. Never implement the cryptographic primitive manually.

**Why:** SRP isolates a security implementation from registration logic; the project explicitly requires PBKDF2.

**Done when:** Correct passwords match, incorrect passwords fail, and equal passwords do not require equal stored hashes.

### 34. Test PBKDF2 behavior

- [ ] Completed

**Create or edit:** auth-service/src/test/java/com/bookstore/auth/security/Pbkdf2PasswordHasherTest.java

**What it should contain:** Test password matching/refusal, distinct salts, and defined malformed-hash handling. Do not assert a fixed generated salt or hash.

**Why:** Behavioral tests verify the contract without coupling tests to random output.

**Done when:** The implementation passes its meaningful hash/match cases.

### 35. Define authentication repositories

- [ ] Completed

**Create or edit:** auth-service/.../repository/UserRepository.java; TokenRepository.java

**What it should contain:** Define user lookup/save and token save/lookup/invalidation operations needed by authentication. Specify duplicate identifier behavior.

**Why:** ISP separates user persistence from token persistence; DIP makes service tests independent of PostgreSQL.

**Done when:** Registration, login, and token checks can be implemented against these contracts.

### 36. Implement token operations

- [ ] Completed

**Create or edit:** auth-service/.../security/TokenService.java

**What it should contain:** Create unpredictable opaque tokens using permitted APIs, store token information, and validate expiry and user association. Define handling of invalid/unknown tokens.

**Why:** SRP keeps token mechanics out of AuthService and the Gateway. A token is not automatically a JWT.

**Done when:** Valid tokens resolve to the correct user/role; invalid or expired tokens are rejected.

### 37. Implement registration and login

- [ ] Completed

**Create or edit:** auth-service/.../service/AuthService.java; exception/AuthenticationException.java; EmailAlreadyUsedException.java

**What it should contain:** Inject repositories, PasswordHasher, and TokenService. Register customers, reject duplicate identifiers, verify credentials, and issue tokens on successful login. Public registration must not accept an arbitrary admin role; document how demo staff accounts are provisioned.

**Why:** SRP and DIP separate use cases from storage and cryptography. Controlled roles prevent privilege escalation.

**Done when:** Successful login issues a usable token and invalid credentials do not.

### 38. Test authentication use cases

- [ ] Completed

**Create or edit:** auth-service/src/test/java/com/bookstore/auth/service/AuthServiceTest.java; security/TokenServiceTest.java

**What it should contain:** Test registration, duplicates, accepted/refused login, token validity/expiry, and role handling with suitable test doubles.

**Why:** Tests establish behavior while keeping infrastructure and hashing implementation tests separate.

**Done when:** Core Auth behavior passes without a PostgreSQL server.

### 39. Implement and test PostgreSQL Auth storage

- [ ] Completed

**Create or edit:** auth-service/resources/db/schema.sql; auth-service/.../repository/PostgreSqlUserRepository.java; PostgreSqlTokenRepository.java; matching *IT.java tests

**What it should contain:** Create consistent user/token tables and repository implementations. Use Testcontainers PostgreSQL to verify uniqueness, hash-data round trips, and token storage/lookup/invalidation. Place resources under src/main/resources and tests under src/test/java.

**Why:** Real constraints enforce user uniqueness; integration tests verify schema/implementation agreement.

**Done when:** Both repository implementations pass against PostgreSQL.

### 40. Expose and start Auth

- [ ] Completed

**Create or edit:** auth-service/.../api/AuthHandler.java; RegisterRequest.java; LoginRequest.java; LoginResponse.java; AuthApplication.java; resources/application.properties

**What it should contain:** Expose registration, login, and the agreed internal token-validation operation. Return only permitted user/token information. Assemble dependencies outside business classes.

**Why:** Transport separation avoids leaking password/hash fields through responses and keeps use cases independently testable.

**Done when:** Required Auth operations work through HTTP without exposing stored password data.

## Order

### 41. Implement cart models

- [ ] Completed

**Create or edit:** order-service/.../model/Cart.java; CartItem.java

**What it should contain:** Represent customer ownership and book quantities; add/update/remove items and reject invalid quantities. Keep collections protected. Define whether repeated adds increase an existing line.

**Why:** Encapsulation avoids inconsistent cart totals/quantities and parallel lists. SRP keeps transport and persistence out of Cart.

**Done when:** Cart operations preserve documented invariants.

### 42. Implement order models

- [ ] Completed

**Create or edit:** order-service/.../model/Order.java; OrderLine.java; OrderStatus.java

**What it should contain:** Represent customer ownership, line snapshots with authoritative purchase prices, reservation/payment references, and lifecycle transitions. Define the statuses required to distinguish successful, failed, and unresolved checkout outcomes.

**Why:** Snapshots preserve purchase history when catalogue prices change. Controlled transitions avoid scattered status assignments.

**Done when:** An order cannot become confirmed before the required successful checkout conditions.

### 43. Test cart and order rules

- [ ] Completed

**Create or edit:** order-service/src/test/java/com/bookstore/order/model/CartTest.java; OrderTest.java

**What it should contain:** Test quantity rules, protected contents, line snapshots, and valid/invalid order transitions.

**Why:** Focused model tests support refactoring without duplicating every accessor.

**Done when:** Model invariants pass with no external services.

### 44. Define cart and order repositories

- [ ] Completed

**Create or edit:** order-service/.../repository/CartRepository.java; OrderRepository.java

**What it should contain:** Define ownership-aware cart access and order persistence/history/admin queries. Include the operations needed to record checkout progress consistently.

**Why:** ISP and DIP separate the use-case storage needs and prevent direct SQL dependencies.

**Done when:** Services can persist/retrieve customer-owned data and required order statuses.

### 45. Define remote service interfaces

- [ ] Completed

**Create or edit:** order-service/.../client/CatalogClient.java; InventoryClient.java; PaymentClient.java

**What it should contain:** Describe authoritative book/price lookup, stock reserve/confirm/release, and simulated payment. Specify accepted, refused, and unknown/unavailable outcomes. Define references needed to avoid duplicate effects.

**Why:** DIP and ISP isolate checkout from HTTP. LSP requires implementations and test doubles to preserve these outcome meanings.

**Done when:** Checkout can depend entirely on these interfaces and distinguish refusal from an uncertain remote result.

### 46. Write checkout rule tests FIRST

- [ ] Completed

**Create or edit:** order-service/src/test/java/com/bookstore/order/service/CheckoutServiceTest.java

**What it should contain:** Before implementing checkout, write failing JUnit tests for empty cart, out-of-stock item, payment refused, and success. Verify payment is not called after stock refusal, refusal triggers reservation release, and only successful completion confirms the order. Use Mockito where useful.

**Why:** This is the explicit TDD requirement: Red, Green, Refactor. Interaction checks here verify required sequencing and compensation.

**Done when:** The tests fail for the intended missing behavior before checkout is implemented; record that step.

### 47. Implement checkout to satisfy the tests

- [ ] Completed

**Create or edit:** order-service/.../service/CheckoutService.java; exception/EmptyCartException.java; CheckoutException.java

**What it should contain:** Inject the focused clients and repositories. Validate the cart, obtain authoritative prices, record progress, reserve stock, request simulated payment, finalize inventory, persist the outcome, and clear the cart after success. Release reservations on definite failure as specified.

**Why:** CheckoutService acts as a Facade for the purchase operation. SRP keeps HTTP/SQL details outside the coordinator; DIP enables isolated tests.

**Done when:** The test-first checkout scenarios pass and an order is never falsely reported as confirmed.

### 48. Handle uncertain checkout failures

- [ ] Completed

**Create or edit:** CheckoutService.java; CheckoutServiceTest.java; docs/design-decisions.md

**What it should contain:** Define behavior for unavailable services, lost responses, repeated checkout, inventory-finalization failure, and order-save failure after remote effects. Do not treat a payment timeout as a definite refusal or blindly repeat payment. Preserve enough progress for a consistent retry/recovery decision.

**Why:** Separate databases cannot share one ordinary local transaction. Explicit failure semantics prevent duplicate charges, hidden reservations, and false success; no new messaging platform is implied.

**Done when:** Additional tests cover the chosen failure/retry rules and the system never reports an uncertain outcome as success.

### 49. Implement cart operations

- [ ] Completed

**Create or edit:** order-service/.../service/CartService.java; service/CartServiceTest.java

**What it should contain:** Inject CartRepository and the catalogue collaborator if needed. Implement customer-owned cart retrieval and item updates; validate referenced books and quantities. Test the use cases.

**Why:** SRP keeps cart editing separate from multi-step checkout; ownership checks prevent cross-customer access.

**Done when:** A customer can manage their cart without changing another customer’s cart.

### 50. Implement order queries

- [ ] Completed

**Create or edit:** order-service/.../service/OrderQueryService.java; exception/OrderNotFoundException.java; service/OrderQueryServiceTest.java

**What it should contain:** Provide customer order history/detail and admin order listings with statuses. Enforce owner/admin access using authenticated identity.

**Why:** Focused query responsibility avoids turning checkout into a God class. Authorization belongs to the operation as well as the screen.

**Done when:** Customers see only their orders; authorized staff can see all orders.

### 51. Implement and test Order persistence

- [ ] Completed

**Create or edit:** order-service/src/main/resources/db/schema.sql; order-service/.../repository/PostgreSqlCartRepository.java; PostgreSqlOrderRepository.java; matching *IT.java tests

**What it should contain:** Create cart/order/line tables and persist ownership, price snapshots, and lifecycle/progress data. Use Testcontainers PostgreSQL to verify updates, associations, and history queries.

**Why:** Integration tests verify real data consistency; persistence adapters preserve the repository contracts.

**Done when:** Cart and order state survives reload with correct ownership, prices, and status.

### 52. Implement synchronous HTTP adapters

- [ ] Completed

**Create or edit:** order-service/.../client/HttpCatalogClient.java; HttpInventoryClient.java; HttpPaymentClient.java; corresponding adapter tests

**What it should contain:** Using the resolved HTTP API and Gson where needed, translate interface operations into documented requests/responses. Propagate correlation IDs and map refusals, unavailable services, and uncertain outcomes correctly.

**Why:** Adapter isolates HTTP/JSON details. LSP requires error semantics to match the client interfaces; compiling alone is insufficient.

**Done when:** Adapters pass request/response/error-mapping checks and CheckoutService contains no transport code.

### 53. Implement simulated Payment endpoint

- [ ] Completed

**Create or edit:** order-service/.../api/SimulatedPaymentHandler.java; matching handler test

**What it should contain:** Implement the agreed deterministic way to simulate accepted and refused payment for demos/tests. Define repeat-call behavior and transaction references. This endpoint remains part of the existing service organization.

**Why:** A focused endpoint avoids mixing simulation behavior into checkout rules. The required payment is simulated, so no real payment provider is added.

**Done when:** Tests can reliably request payment acceptance/refusal and repeat calls have defined outcomes.

### 54. Expose and start Order

- [ ] Completed

**Create or edit:** order-service/.../api/CartHandler.java; OrderHandler.java; AddCartItemRequest.java; CheckoutRequest.java; OrderResponse.java; OrderApplication.java; resources/application.properties

**What it should contain:** Map documented cart/checkout/history/admin requests to services. Use authenticated identity instead of trusting a submitted customer ID. Assemble concrete collaborators in the entry point.

**Why:** SRP separates HTTP from coordination; controlled identity and role checks protect ownership.

**Done when:** Required Order operations work through the service API and expose meaningful errors.

## Contracts

### 55. Write Inventory consumer contracts

- [ ] Completed

**Create or edit:** order-service/src/test/java/com/bookstore/order/contract/InventoryConsumerContractTest.java; contracts/inventory-api/; order-service/src/test/resources/wiremock/

**What it should contain:** Write WireMock stubs expressing Order’s expectations of Inventory requests, responses, and important failures. Keep contract fixtures in a clear location shared with provider verification.

**Why:** Explicit contracts reduce coupling through undocumented assumptions. WireMock is required by the brief.

**Done when:** HttpInventoryClient passes against the stubs used to express the contract.

### 56. Verify the contracts against real Inventory

- [ ] Completed

**Create or edit:** inventory-service/src/test/java/com/bookstore/inventory/contract/InventoryProviderContractIT.java

**What it should contain:** Use the agreed contract fixtures to make requests to the running Inventory implementation with isolated database state. Verify real responses match the consumer’s expectations.

**Why:** Consumer stubs alone can be wrong; provider verification catches divergence between mocks and the actual service.

**Done when:** The same contract expectations pass against real Inventory and its MySQL storage.

## Gateway

### 57. Implement routing

- [ ] Completed

**Create or edit:** api-gateway/.../routing/Route.java; Router.java; routing/RouterTest.java

**What it should contain:** Define documented route mappings and unknown-route behavior. Select destination services without introducing catalogue/order business logic.

**Why:** SRP keeps routing cohesive; focused tests prevent accidentally sending operations to the wrong service.

**Done when:** All required public routes map correctly and unknown routes fail predictably.

### 58. Implement token validation and authorization

- [ ] Completed

**Create or edit:** api-gateway/.../security/TokenValidator.java; AuthServiceTokenValidator.java; AuthorizationChecker.java; matching tests

**What it should contain:** Validate tokens using the agreed Auth interaction. Identify public and protected routes; enforce customer/admin operations. Reject invalid tokens and define Auth-unavailable behavior.

**Why:** DIP isolates token verification behind a focused abstraction. Authorization is distinct from authentication.

**Done when:** Unauthenticated/unauthorized requests cannot reach protected operations.

### 59. Implement correlation ID propagation

- [ ] Completed

**Create or edit:** api-gateway/.../request/CorrelationIdManager.java; request/CorrelationIdManagerTest.java

**What it should contain:** Read or generate the agreed correlation ID, pass it to downstream services, and return it in responses. Define handling of invalid supplied values.

**Why:** SRP centralizes request tracing behavior rather than duplicating it across route branches.

**Done when:** A request can be traced through Gateway and downstream calls using the same ID.

### 60. Implement forwarding and start Gateway

- [ ] Completed

**Create or edit:** api-gateway/.../routing/ServiceForwarder.java; GatewayHandler.java; GatewayApplication.java; resources/application.properties; matching integration tests

**What it should contain:** Use the resolved HTTP API to forward allowed requests and preserve relevant request/response information. Compose routing, auth, and correlation-ID behavior; map service-unavailable failures clearly.

**Why:** Composition keeps the Gateway coordinator small and avoids duplicating rules or mixing checkout into forwarding.

**Done when:** Required APIs work through the Gateway and downstream failures produce useful responses.

## Operations

### 61. Add health endpoints to every backend application

- [ ] Completed

**Create or edit:** api-gateway, auth-service, catalog-service, inventory-service, order-service: api/HealthHandler.java or equivalent API package; configuration; health tests

**What it should contain:** Expose /health with a documented readiness criterion. For database-backed services, define whether database availability is necessary to report ready. Exclude business data and secrets from responses.

**Why:** The PDF requires checks used for deployment/rollback. A meaningful health result avoids accepting an unusable deployment.

**Done when:** Every backend has a testable /health endpoint suitable for Compose/deployment checks.

## JavaFX

### 62. Create the client entry point and composition

- [ ] Completed

**Create or edit:** bookstore-client/.../BookstoreApplication.java; resources/

**What it should contain:** Create the JavaFX application and assemble session, navigation, API clients, views, and controllers. Add JavaFX dependencies/build configuration when this stage starts.

**Why:** Composition root centralizes wiring; SRP keeps the entry point from becoming the entire application.

**Done when:** A JavaFX window opens with its dependencies connected; no backend or database secrets are embedded in the client.

### 63. Implement the shared Gateway communication client

- [ ] Completed

**Create or edit:** bookstore-client/.../api/GatewayClient.java; api/GatewayClientTest.java

**What it should contain:** Use the permitted HTTP API for requests through the Gateway. Centralize token headers, base URL, serialization with Gson, response parsing, and clear unavailable-service errors.

**Why:** SRP and reuse avoid duplicated HTTP/authentication code in every controller. This is client infrastructure, not direct database access.

**Done when:** A client request can reach the Gateway and map expected successes/failures.

### 64. Implement focused client API wrappers

- [ ] Completed

**Create or edit:** bookstore-client/.../api/AuthApiClient.java; CatalogApiClient.java; InventoryApiClient.java; OrderApiClient.java

**What it should contain:** Expose Java operations for the required screens using GatewayClient. Map each operation to its documented API; do not call backend services directly.

**Why:** ISP prevents every controller from depending on one giant API class. Adapter separates screen needs from transport representations.

**Done when:** Each required screen operation has a focused callable API method.

### 65. Implement session and navigation

- [ ] Completed

**Create or edit:** bookstore-client/.../session/UserSession.java; navigation/Navigator.java; matching tests where useful

**What it should contain:** Hold authenticated user/token/role in the session and switch screens using Navigator. Pass the same session where needed instead of adding global access. Clear stale session state when appropriate.

**Why:** Explicit dependencies avoid unnecessary Singleton/global-state coupling. Navigation separation keeps screen-switching code out of business models.

**Done when:** Login state reaches the required collaborators and customer/admin navigation is consistent.

### 66. Implement login screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/LoginView.java; controller/LoginController.java

**What it should contain:** Build JavaFX login controls directly in Java. Call AuthApiClient; update UserSession; navigate on success; display invalid credentials and unavailable-service errors.

**Why:** View/controller separation prevents a UI class from mixing rendering, HTTP, and authentication rules.

**Done when:** Valid users can log in and failures are understandable.

### 67. Implement registration screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/RegisterView.java; controller/RegisterController.java

**What it should contain:** Create registration controls, basic input feedback, and Auth API calls. Display duplicate identifier failures and successful registration.

**Why:** Focused screen responsibility avoids adding registration branches to a large login controller. Backend validation remains authoritative.

**Done when:** A new customer can register through the Gateway.

### 68. Implement catalogue presentation model

- [ ] Completed

**Create or edit:** bookstore-client/.../model/BookViewModel.java

**What it should contain:** Represent book information needed by the grid, covers, search results, and filters. Keep JavaFX presentation concerns separate from backend entities.

**Why:** Separate presentation data reduces coupling between service internals and UI controls.

**Done when:** The model supports the required grid and can be populated from catalogue responses.

### 69. Implement catalogue screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/CatalogView.java; controller/CatalogController.java; resources/images/default-cover.png

**What it should contain:** Display catalogue covers and information, search/filter controls, and add-to-cart actions. Use CatalogApiClient/OrderApiClient. Provide a fallback when a cover is unavailable. Use a simple local placeholder asset.

**Why:** SRP separates rendering from orchestration; graceful cover handling supports the required UI without an additional product feature.

**Done when:** Books load through the Gateway, filters/search work, and a customer can add a book to their cart.

### 70. Implement observable cart presentation

- [ ] Completed

**Create or edit:** bookstore-client/.../model/CartViewModel.java

**What it should contain:** Represent displayed cart lines, quantity changes, and totals with appropriate JavaFX observable data. Keep backend totals/prices authoritative for purchase.

**Why:** Observer allows dependent UI controls to update when cart data changes, avoiding repeated manual refresh code. This is local UI observation, not asynchronous microservice messaging.

**Done when:** Displayed totals and item quantities update consistently from cart state changes.

### 71. Implement cart screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/CartView.java; controller/CartController.java

**What it should contain:** Display the cart, update quantities, remove items, and navigate to checkout. Use the focused API wrapper and CartViewModel.

**Why:** SRP keeps cart interaction separate from payment coordination.

**Done when:** Cart changes are reflected by the backend and displayed correctly.

### 72. Implement checkout screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/CheckoutView.java; controller/CheckoutController.java

**What it should contain:** Show the order summary and invoke backend checkout. Display accepted, stock-refused, payment-refused, unavailable, and unresolved outcomes accurately. Avoid duplicate submissions while a request is in progress.

**Why:** The backend owns purchase rules. A thin controller prevents business logic duplication and misleading success messages.

**Done when:** The screen reports the actual checkout outcome without freezing interaction.

### 73. Implement order history screen

- [ ] Completed

**Create or edit:** bookstore-client/.../model/OrderViewModel.java; view/OrderHistoryView.java; controller/OrderHistoryController.java

**What it should contain:** Display the logged-in customer’s orders, line information as needed, and statuses from OrderApiClient.

**Why:** A focused query screen avoids mixing history and checkout coordination.

**Done when:** The customer can see their own confirmed/failed/pending outcomes as defined by the backend.

### 74. Implement admin books screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/AdminBooksView.java; controller/AdminBooksController.java

**What it should contain:** Provide add/edit book forms, author/category selection or inputs consistent with the API, and validation/error feedback. Use CatalogApiClient.

**Why:** SRP separates administration from customer browsing. Access control must also be enforced by backend operations.

**Done when:** Authorized staff can add/edit books and see the changes in the catalogue.

### 75. Implement admin stock screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/AdminStockView.java; controller/AdminStockController.java

**What it should contain:** Display stock for books and submit valid quantity changes through InventoryApiClient. Show rejected updates clearly.

**Why:** Inventory ownership is preserved: the client does not update Catalog to change stock.

**Done when:** Authorized staff can update stock and the service enforces inventory rules.

### 76. Implement admin orders screen

- [ ] Completed

**Create or edit:** bookstore-client/.../view/AdminOrdersView.java; controller/AdminOrdersController.java

**What it should contain:** Display all orders and their statuses using the authorized Order API. Include clear load/unavailable states.

**Why:** Focused controllers avoid a giant admin class combining unrelated responsibilities.

**Done when:** Authorized staff can follow all orders with their current statuses.

### 77. Verify UI responsiveness and error handling

- [ ] Completed

**Create or edit:** All JavaFX controllers; client tests and docs/test-plan.md

**What it should contain:** Keep network work off the JavaFX UI thread using an explicitly permitted approach; apply display updates on the UI thread. Verify busy/empty/error states, role navigation, and unavailable services. Resolve unintroduced threading APIs before using them.

**Why:** Responsiveness and clear failure messages are required observable behavior. Separation of UI and communication makes failures easier to handle.

**Done when:** A slow or unavailable service does not freeze the interface or show false success.

## System tests

### 78. Implement the required purchase scenario

- [ ] Completed

**Create or edit:** e2e-tests/src/test/java/com/bookstore/e2e/RegisterAndBuyBooksIT.java; e2e-tests/pom.xml

**What it should contain:** Prepare isolated known book/stock data, register a customer, buy two books through the Gateway with successful simulated payment, then verify order success and stock decreased by the correct quantities. Configure repeatable test execution.

**Why:** E2E tests verify the integrated workflow that isolated tests cannot prove. This scenario is explicitly required by the PDF.

**Done when:** The scenario passes against the complete running stack and can be repeated without state conflicts.

### 79. Document verification commands and results

- [ ] Completed

**Create or edit:** docs/test-plan.md

**What it should contain:** List actual commands for unit, repository, contract, and E2E tests. State their prerequisites and distinguish implemented checks from planned checks. Include key manual JavaFX scenarios.

**Why:** Traceability prevents confusing a folder/workflow definition with evidence that functionality works.

**Done when:** A teammate can reproduce the checks and identify what remains unverified.

## Containers

### 80. Containerize each backend application

- [ ] Completed

**Create or edit:** api-gateway/Dockerfile; auth-service/Dockerfile; catalog-service/Dockerfile; inventory-service/Dockerfile; order-service/Dockerfile

**What it should contain:** Build a runnable image per backend using the selected Java version. Define runtime entry points and configuration injection without embedding credentials.

**Why:** Independent deployment preserves microservice boundaries and repeatable environments.

**Done when:** Each image starts its actual application and exposes the configured service port/health operation.

### 81. Compose the complete backend stack

- [ ] Completed

**Create or edit:** docker-compose.yml; .env.example; database initialization configuration

**What it should contain:** Define the five backends and their separate required databases, persistence volumes, network configuration, health checks, and startup readiness. Document placeholder environment values. Configure the client Gateway URL separately.

**Why:** Compose provides the required reproducible stack; separate database ownership avoids schema coupling.

**Done when:** docker compose up --wait starts a usable backend stack with all required health checks passing.

## CI/CD

### 82. Add per-service workflows

- [ ] Completed

**Create or edit:** .github/workflows/gateway-ci.yml; auth-ci.yml; catalog-ci.yml; inventory-ci.yml; order-ci.yml

**What it should contain:** On push, use path filters to build and test changed services. Account for parent POM, contract, or shared configuration changes affecting multiple modules. Run the relevant real tests and image builds.

**Why:** CI catches integration regressions; dependency-aware filters avoid skipping affected services.

**Done when:** A relevant push triggers affected workflows and a failing test fails CI.

### 83. Add client build workflow

- [ ] Completed

**Create or edit:** .github/workflows/client-ci.yml

**What it should contain:** Build/test the JavaFX client on relevant pushes using the selected Java version and explicit build configuration.

**Why:** A separate client workflow keeps desktop build concerns distinct from backend deployment.

**Done when:** Client changes are built and meaningful automated checks run in CI.

### 84. Add composed-stack E2E workflow

- [ ] Completed

**Create or edit:** .github/workflows/e2e.yml

**What it should contain:** On every push, start the composed stack with docker compose up --wait, run the required Gateway-based E2E test, capture useful failure output, and clean up runner resources.

**Why:** This is required system-level CI coverage; a Maven context-startup check is not an E2E purchase test.

**Done when:** CI succeeds only when the composed-stack purchase scenario passes.

### 85. Implement deployment and rollback scripts

- [ ] Completed

**Create or edit:** deployment/deploy.sh; deployment/rollback.sh

**What it should contain:** Record previous deployed image tags; pull and start the selected tested images; verify every /health endpoint; restore previous tags on failed readiness and verify recovery. Keep deployment state/configuration on the demo machine.

**Why:** Rollback limits the impact of a failed release and is explicitly required by the brief.

**Done when:** A demonstrated failing-health deployment restores the previous working image set.

### 86. Add main-branch deployment workflow

- [ ] Completed

**Create or edit:** .github/workflows/deploy.yml; GitHub deployment secrets/configuration

**What it should contain:** After required checks pass on main, push the service images to GHCR, connect using an SSH action, and invoke deployment on the demo machine. Use immutable image references/tags and managed secrets. Coordinate job dependencies explicitly across workflows.

**Why:** Passing tests must gate deployment. Immutable references make the tested/deployed/rollback versions identifiable.

**Done when:** A successful main push deploys the tested version; failed health triggers rollback.

### 87. Add version-tag releases and client installers

- [ ] Completed

**Create or edit:** .github/workflows/release.yml; bookstore-client packaging configuration

**What it should contain:** On version tags, build and push each backend image to GHCR with the version tag. Build real JavaFX installers using a resolved permitted packaging approach, then attach installers and docker-compose.yml to the GitHub Release.

**Why:** The brief requires downloadable installers and a runnable composed system; a plain source ZIP is not an installer.

**Done when:** A versioned release contains the requested images, working client installers, and Compose file.

## Design review

### 88. Create diagrams matching the implementation

- [ ] Completed

**Create or edit:** docs/uml/use-cases.puml; class-diagram.puml; checkout-sequence.puml; order-state.puml; deployment.puml

**What it should contain:** Describe customer/admin interactions, actual class dependencies, checkout success/failure sequence, order transitions, and deployed services/databases. Use the diagram notation taught in the UML lectures. The .puml files are diagram source files, not runtime dependencies.

**Why:** UML communicates the implemented design and exposes misplaced responsibilities or missing failure transitions.

**Done when:** Diagrams agree with the code and required scenarios, including reservation release on failure.

### 89. Review SOLID and justified patterns

- [ ] Completed

**Create or edit:** docs/design-decisions.md; affected production classes

**What it should contain:** Record concrete examples: SRP in model/service/API separation; DIP through injected repositories/clients; ISP in focused contracts; LSP in consistent outcome semantics; OCP where an actual alternative implementation can be supplied. Explain HTTP adapters, checkout Facade, and local UI Observer. Refactor only when a real problem is found.

**Why:** Avoid pattern inflation and speculative abstractions. KISS/YAGNI matter alongside SOLID; naming a class Factory or State does not implement the pattern.

**Done when:** Each claimed principle/pattern has an actual code example and a concrete problem it solves; no forced Singleton/Builder/State hierarchy exists.

## Completion

### 90. Run the final acceptance check

- [ ] Completed

**Create or edit:** README.md; TASKS.md; docs/test-plan.md; release artifacts

**What it should contain:** Verify every original PDF feature, required test, deployment condition, and release attachment. Update the README to reflect actual behavior and supported commands. Mark a task complete only when its Done condition has evidence.

**Why:** Accurate documentation and traceability prevent claiming scaffolding is a finished application.

**Done when:** All required behaviors and checks have reproducible evidence; unresolved choices or failures remain visible.

