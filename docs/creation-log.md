# Bookstore creation log

Catalog sections come first, followed by Inventory, Order, Gateway and Auth.

## Author creation

| Situation | What Catalog does |
| --- | --- |
| Name is blank or the birth date is in the future | Rejects the request before querying PostgreSQL. |
| No author matches the name | Creates an author with a generated ID. |
| Exactly one author has matching details and zero books | Reuses that author automatically. |
| Two or more authors qualify for reuse | Returns the eligible authors so the caller can choose by ID. |
| Same-name authors exist, but none qualify for reuse | Returns the same-name candidates. If the caller confirms a different person and no author qualifies after rechecking, it creates a new record. |

### PostgreSQL transaction

We use `commit()` and `rollback()` in **`PostgresAuthorRepository.resolveAuthor()`**. Both the first author creation request and the **“Create a different person”** confirmation call this method. [PostgresAuthorRepository.java, line 109](../catalog-service/src/main/java/com/bookstore/catalog/repository/postgres/PostgresAuthorRepository.java#L109)

| Line | Code | Why we use it |
| --- | --- | --- |
| 116 | `setTransactionIsolation(READ_COMMITTED)` | Makes the lookup see committed data. |
| 120 | `setAutoCommit(false)` | Keeps the author lookup, book check, and possible insert in one transaction. |
| 123 | `lockTables(connection)` | Prevents concurrent writes from changing the author matches or book links while the repository decides what to do. |
| 154 | `connection.commit()` | Saves the new author if one was inserted and releases the locks. The repository also commits when it reuses an author or returns candidates, because it still needs to end the transaction and release the locks. |
| 159 | `connection.rollback()` | If an error occurs during the transaction, discards any uncommitted changes before the error is passed back to the caller. |

**Example.** Two admins submit the same new author at the same time. The first request locks the tables, checks for matches, inserts the author, and commits. The second request then sees the committed author and can reuse that record if it has zero books. The transaction groups the steps, and the locks prevent both requests from deciding to insert based on the same empty result.

### Service and repository methods

| `AuthorService` method | `AuthorRepository` method | What they do |
| --- | --- | --- |
| `listAuthors()` | `findAll()` | List authors in ID order. |
| `findAuthorsByName(name)` | `findByName(name)` | Normalize the input and return all authors with that name, ignoring case, in ID order. |
| `findAuthorById(id)` | `findById(id)` | Look up one author by ID. The repository returns `null` for an unknown ID. The service rejects nonpositive IDs and throws `NoSuchElementException` for an unknown positive ID. |
| `addAuthor(name, birthDate, nationality)` | `addIfNameAbsent(name, birthDate, nationality)` | Validate the first request and return a new author, a reused author, or candidates for selection. |
| `createDifferentPerson(name, birthDate, nationality)` | `add(name, birthDate, nationality)` | Validate the confirmed request and recheck the matches. Create a new author only when no record qualifies for reuse. |

`CreationResult` reports the outcome through `createdAuthor()`, `reusedAuthor()`, and `matches()`. When the service returns candidates, the caller uses the selected author's ID when saving the book.

### Private helpers

| Method | What it does |
| --- | --- |
| `AuthorService.requireName()` | Normalizes whitespace and rejects a missing or blank name. |
| `AuthorService.validateBirthDate()` | Accepts a missing birth date, today, or a past date. Rejects future dates. |
| `optionalText()` in the service and repository | Strips the ends of a nationality value and converts blank input to `null`. |
| `AuthorService.toCreationResult()` | Copies the repository's `AddResult` fields into the service result. |
| `PostgresAuthorRepository.resolveAuthor()` | Runs the common transaction for the first attempt and the confirmed request. |
| `PostgresAuthorRepository.lockTables()` | Locks `authors` and `books` for the duration of the decision. |
| `PostgresAuthorRepository.findMatches()` | Finds records with the requested full name after normalizing stored whitespace and ignoring case. |
| `PostgresAuthorRepository.findReusableAuthors()` | Keeps the candidates whose birth date and nationality match and who have zero books. |
| `PostgresAuthorRepository.sameNationality()` | Compares normalized nationalities without regard to case. Two missing values count as equal. |
| `PostgresAuthorRepository.hasBooks()` | Checks whether any book references the author ID. |
| `PostgresAuthorRepository.insertAuthor()` | Inserts the author and returns the saved row with its generated ID. |
| `PostgresAuthorRepository.readAuthor()` | Builds an `Author` from one JDBC result row. |

### Author model

- `getId()`, `getName()`, `getBirthDate()`, and `getNationality()` read the author's fields.
- `Builder.id()`, `name()`, `birthDate()`, and `nationality()` set the corresponding fields before construction.
- `Builder.validate()` checks the name. `Builder.build()` also requires an ID and creates the `Author`.

### Design patterns

- **Builder.** `Author.Builder` sets the author's fields step by step. `build()` checks the required fields and returns an immutable `Author`.
- **Adapter.** `PostgresAuthorRepository` implements `AuthorRepository`. It translates author operations into SQL and JDBC calls, then maps database rows back to `Author` objects.

### SOLID principles

| Principle | How the author code uses it |
| --- | --- |
| Single Responsibility | `Author` holds the author data, `AuthorService` validates requests, and `PostgresAuthorRepository` handles SQL and transactions. |
| Open/Closed | Another `AuthorRepository` implementation can be supplied without changing `AuthorService`. |
| Liskov Substitution | Any replacement repository must preserve the behavior the service expects. For example, `findById()` returns `null` for an unknown ID, and creation returns a created author, a reused author, or candidates. |
| Interface Segregation | `AuthorRepository` exposes author lookup and creation. Book operations have their own `BookRepository` interface. |
| Dependency Inversion | `AuthorService` receives an `AuthorRepository` through its constructor. The service tests supply a mock through the same interface. |

## Book persistence

[`PostgresBookRepository`](../catalog-service/src/main/java/com/bookstore/catalog/repository/postgres/PostgresBookRepository.java) implements `BookRepository` for PostgreSQL.

### Repository methods

| Method | What it does |
| --- | --- |
| `findById(long id)` | Reads one book by ID. It joins `books`, `authors`, and `categories` to build the full `Book`. Returns `null` if the book does not exist. |
| `search(String title, Long authorId, Long categoryId)` | Finds books that satisfy every supplied filter. The title search matches part of the title, ignoring case. A blank title or a `null` filter is skipped. Returns an empty list when nothing matches. |
| `add(title, author, category, priceInCentimes, coverReference)` | Validates the book, inserts it, and returns it with the PostgreSQL-generated ID. `statement.setLong(2, author.getId());` fills the second `?` in the `INSERT`, which corresponds to `author_id`. Choosing author 27 stores `27` in `books.author_id`, even if author 12 has the same name. |
| `update(Book book)` | Saves the book's new title, author, category, price, and cover using its existing ID. Throws `NoSuchElementException` if no row was updated. |

### Private helpers

| Method | What it does |
| --- | --- |
| `bindBookFields(...)` | Fills the five SQL placeholders shared by `add()` and `update()` with the title, author ID, category ID, price, and cover. |
| `readBook(ResultSet result)` | Converts one joined row into a `Book` with its `Author` and `Category`. Both `findById()` and `search()` use it. |
| `titlePattern(String title)` | Turns `java` into `%java%` so it can match anywhere in a title. It escapes `%`, `_`, and `!` in the input so the search treats them as literal characters. |

### Design patterns

- **Builder.** `Book.Builder` sets the book fields step by step. `validate()` checks the title, author, category, and price before PostgreSQL generates an ID. `build()` also requires the ID to construct the `Book`.
- **Adapter.** `PostgresBookRepository` implements `BookRepository`. It translates book operations into SQL and JDBC calls, then maps joined rows back to `Book`, `Author`, and `Category` objects.

### SOLID principles

| Principle | How the book code uses it |
| --- | --- |
| Single Responsibility | `Book` defines valid book data, `BookService` checks that the selected author and category exist, and `PostgresBookRepository` handles SQL and row mapping. |
| Open/Closed | Another `BookRepository` implementation can be supplied without changing `BookService`. |
| Liskov Substitution | A replacement repository must preserve the contract. For example, `findById()` returns `null` for an unknown ID, `search()` returns an empty list when nothing matches, and `update()` throws `NoSuchElementException` for an unknown ID. |
| Interface Segregation | `BookRepository` exposes book lookup, search, creation, and updates. Author and category operations have their own interfaces. |
| Dependency Inversion | `BookService` receives `BookRepository`, `AuthorRepository`, and `CategoryRepository` through its constructor. The service tests supply mocks through those interfaces. |

**DRY.** `add()` and `update()` share `bindBookFields()`. `findById()` and `search()` share `readBook()`. Each pair uses the same field mapping in one place.

## Repository creation and dependency injection

### Abstract Factory

Abstract Factory provides one object that creates a family of related objects. Catalog's family contains a book repository, an author repository, and a category repository for the same storage backend.

| Role | Class or interface | What it does |
| --- | --- | --- |
| Abstract factory | `CatalogRepositoryFactory` | Declares the three repository creation methods and returns repository interfaces. |
| Concrete factory | `PostgresCatalogRepositoryFactory` | Implements those methods by constructing the PostgreSQL repositories with the supplied `DatabaseConnection`. |
| Abstract products | `BookRepository`, `AuthorRepository`, `CategoryRepository` | Define the operations that the services use. |
| Concrete products | `PostgresBookRepository`, `PostgresAuthorRepository`, `PostgresCategoryRepository` | Implement the operations with PostgreSQL and JDBC. |
| Client | `CatalogApplication` | Chooses the PostgreSQL factory, asks it for the repositories, and passes them to `BookService`. |

For example, the concrete factory implements the book creation method this way.

```java
@Override
public BookRepository createBookRepository() {
    return new PostgresBookRepository(database);
}
```

The other two methods create the author and category repositories. All three receive the same database configuration. Each operation still opens its own JDBC connection. Creating the repositories through one factory does not put their operations into a shared transaction.

This factory groups the backend selection in one place. A future factory for another storage backend would implement the same three methods and return compatible repositories. `BookService` could continue using the repository interfaces.

### Constructor dependency injection

A dependency is an object another object needs to do its work. `BookService` needs three repositories. Constructor dependency injection means creating those repositories outside the service and passing them into its constructor.

`CatalogApplication.start()` creates and connects the objects.

```java
CatalogRepositoryFactory factory =
        new PostgresCatalogRepositoryFactory(database);

BookService books = new BookService(
        factory.createBookRepository(),
        factory.createAuthorRepository(),
        factory.createCategoryRepository());
```

The factory creates the dependencies. The `new BookService(...)` call injects them. `BookService` stores them in its `private final` fields and uses them for lookups, validation, and persistence. Its constructor accepts repository interfaces, so callers can provide PostgreSQL implementations or Mockito test doubles.

The same technique appears in `new PostgresCatalogRepositoryFactory(database)` and `new CatalogHandler(books, database, gson)`. The application supplies the database configuration to the factory and supplies the service, database configuration, and JSON converter to the handler.

### Dependency Inversion

Dependency Inversion is the SOLID principle behind the repository interfaces. The business service depends on `BookRepository`, `AuthorRepository`, and `CategoryRepository`. The PostgreSQL classes implement those interfaces. This allows database implementation details to change behind the contracts the service uses.

Constructor injection is how the application supplies those implementations. In `BookServiceTest`, Mockito repositories are passed through the same constructor, allowing the service rules to run without PostgreSQL. Abstract Factory handles creation of the related repository objects, while constructor injection supplies those objects to their consumer.

## Read-only Catalog HTTP API

The API allows a client to check database connectivity, list and filter books, and look up a book by ID.

```text
GET /books?authorId=27
        ↓
CatalogHandler
        ↓
BookService
        ↓
PostgresBookRepository
        ↓
PostgreSQL
        ↓
BookResponse → Gson → JSON response
```

### CatalogApplication.java

`main()` reads `DB_URL`, `DB_USER`, and `DB_PASSWORD` from the environment. `CATALOG_PORT` defaults to `8081`. It passes the database configuration and port to `start()`.

`start()` performs the setup in this order.

1. Create `PostgresCatalogRepositoryFactory` with the database configuration.
2. Create the repositories through the factory and inject them into `BookService`.
3. Create Gson with `serializeNulls()` so an absent cover becomes `"coverReference": null`.
4. Inject the service, database configuration, and Gson into `CatalogHandler`.
5. Register `/health` and `/books` and start `HttpServer`.

The method returns the server so HTTP tests can stop it afterward.

### PostgresCatalogRepositoryFactory.java

The factory implements `CatalogRepositoryFactory` and creates the PostgreSQL family described in the Abstract Factory section above.

| Method | Object it creates |
| --- | --- |
| `createBookRepository()` | `PostgresBookRepository` |
| `createAuthorRepository()` | `PostgresAuthorRepository` |
| `createCategoryRepository()` | `PostgresCategoryRepository` |

Each repository receives the same database configuration and opens its own connections for database operations.

### BookResponse.java

`BookResponse` defines the fields returned as JSON. `from(Book book)` copies the values from a domain `Book` into the response record, including the author and category display names.

```json
{
  "id": 42,
  "title": "Java illustré",
  "authorId": 27,
  "authorName": "Ahmed Hassan",
  "categoryId": 3,
  "categoryName": "Programming",
  "priceInCentimes": 12000,
  "coverReference": null
}
```

List and detail responses use the same mapping. This gives clients a defined response structure while internal model details can evolve.

### CatalogHandler.java

`CatalogHandler` implements `HttpHandler`. The HTTP server calls `handle()` for requests matching its registered contexts. Each `HttpExchange` represents one request and its response.

| Method | What it does |
| --- | --- |
| `handle(exchange)` | Matches the path, requires `GET`, selects the operation, catches failures, and closes the exchange in `finally`. |
| `checkHealth(exchange)` | Opens a PostgreSQL connection. Returns `200` on success or `503` on connection failure. Try-with-resources closes the connection. |
| `listBooks(exchange)` | Parses and validates filters, calls `BookService.searchBooks(...)`, maps the results to `BookResponse`, and returns a JSON array. |
| `findBook(exchange, value)` | Validates the book ID and calls `BookService.findBookById(...)`. Returns one JSON object or `404` when the book is unknown. |
| `parseFilters(rawQuery)` | Decodes parameters into a map. Accepts `title`, `authorId`, and `categoryId`. Rejects unknown or repeated parameters and NUL characters. |
| `optionalId(value, field)` | Returns `null` when a numeric filter is omitted. Otherwise calls `positiveId()`. |
| `positiveId(value, field)` | Converts a value to `long` and requires it to be greater than zero. Rejects empty, invalid, and out-of-range values. |
| `sendError(exchange, status, message)` | Returns `code`, `message`, and `correlationId` using the shared error helper. |
| `sendJson(exchange, status, response)` | Converts the response to JSON, encodes it as UTF-8, sends the status and content type, and writes the bytes. Uses the byte count for the response length. |

For example, `GET /books?title=clean%20code&authorId=27` becomes this service call after decoding and validation.

```java
books.searchBooks("clean code", 27L, null);
```

The missing category filter becomes `null`. The repository applies all supplied filters together.

| Situation | Response |
| --- | --- |
| PostgreSQL connection succeeds during `/health` | `200` with no body |
| PostgreSQL connection fails during `/health` | `503 SERVICE_UNAVAILABLE` with the common JSON error body |
| Successful book list or search | `200` with a JSON array, including `[]` for no results |
| Existing book ID | `200` with one JSON object |
| Invalid filter or book ID | `400` with an error message |
| Unknown book or unsupported path, including `/books/` and `/bookshelf` | `404` |
| Unsupported method on a recognized route | `405` with `Allow: GET` |
| Database query failure | `503 SERVICE_UNAVAILABLE` with a generic message. The exception and correlation ID are logged on the server. |
| Unexpected application failure | `500 INTERNAL_ERROR` with a generic message. |

### CatalogApiIT.java

The tests start a real HTTP server on an available port and use PostgreSQL inside a disposable Testcontainer. Each test stops its server afterward.

- `returnsTheExpectedStatus()` uses parameterized cases for routes, invalid IDs, repeated and unknown filters, NUL input, and unsupported methods.
- `listsFiltersAndReadsBooksWithUtf8AndAnAbsentCover()` inserts a book and checks list and detail responses, filters, accented text, and a null cover.
- `reportsDatabaseFailuresWithoutExposingTheirDetails()` uses Mockito to make `getConnection()` throw an exception. It checks that `/health` and `/books` return `503 SERVICE_UNAVAILABLE` without exposing database details.
- `request()` sends an HTTP request, checks the status and response headers, and reads the UTF-8 response body.

### api/package-info.java

This file documents the API package. The handlers and response classes provide the runtime behavior.

### Shared errors and correlation IDs

| File or method | What it does |
|---|---|
| `ErrorResponse` | Defines the common JSON fields `code`, `message`, and `correlationId`. |
| `CatalogErrors.beginRequest(exchange)` | Preserves an acceptable incoming `X-Correlation-Id`, or generates a UUID. Sets the response header for successful and failed requests. IDs allow 1 to 128 letters, digits, dots, underscores, or hyphens. |
| `CatalogErrors.send(...)` | Sends the common error body as UTF-8 JSON. Missing books use `BOOK_NOT_FOUND`; unknown routes use `ROUTE_NOT_FOUND`. |
| `CatalogErrors.failure(...)` | Finds SQL exceptions in the cause chain and returns `503 SERVICE_UNAVAILABLE`. Other unexpected failures return `500 INTERNAL_ERROR`. Client messages omit internal exception details. |
| `CatalogErrors.log(...)` | Logs the correlation ID and exception so a request can be traced. |
| `CatalogApplication` | Registers the existing handlers and a fallback handler so unknown routes also receive JSON errors and a correlation ID. |

The read, lookup and admin handlers use the same helper. A successful `/health` still
has an empty body; a failed `/health` returns the common JSON error with status 503.
Catalog currently makes no downstream HTTP calls. Future clients must forward the
same ID. Correlation IDs identify requests; they do not authenticate users.

### Unit and database integration tests

| Test or configuration | What it does |
|---|---|
| `CatalogErrorsTest` | Tests shared errors, correlation IDs, health and SQL failures over HTTP using Mockito, without a database. |
| `CatalogTestDatabase` | Base class with a JUnit-managed PostgreSQL Testcontainer. Applies the schema when the container starts and clears only its tables before each test. Connection details come from the container. |
| `PostgresAuthorRepositoryIT` | Keeps author creation, reuse, candidate selection and transaction checks against real PostgreSQL. |
| `PostgresBookRepositoryIT` | Keeps insertion, editing, filters and author-ID selection checks against real PostgreSQL. |
| `CatalogApiIT` | Keeps read and lookup HTTP tests, checking response correlation IDs and structured errors. |
| `AdminBookApiIT` | Keeps write validation and persistence tests, checking error codes and correlation IDs. |
| Surefire / `mvn test` | Runs `*Test` classes without PostgreSQL or Docker. |
| Failsafe / `mvn verify` | Also runs `*IT` classes; Docker must be running. Container startup failures fail the build. |
| CI | Uses runner Docker for Testcontainers; no fixed PostgreSQL service, password or manual schema initialization. |

The container lifecycle is managed by JUnit and Testcontainers. The tests never use
the application's `DB_URL` or the local `bookstore_catalog` database. This setup
changes test infrastructure, not author resolution or book persistence rules.

### Types of tests and techniques used

| Type | What it checks | Examples |
|---|---|---|
| Unit tests | One model or service independently, with dependencies replaced where needed. | `AuthorTest`, `BookTest`, `CategoryTest`, `AuthorServiceTest`, `BookServiceTest` |
| Repository integration tests | Repository code and real PostgreSQL working together. | `PostgresAuthorRepositoryIT`, `PostgresBookRepositoryIT` |
| HTTP integration tests | Requests passing through handlers, services and PostgreSQL. These are a form of integration testing. | `CatalogApiIT`, `AdminBookApiIT` |

| Technique | How Catalog uses it |
|---|---|
| Mockito mocks and spies | Replace dependencies or simulate database failures without stopping PostgreSQL. |
| Parameterized tests | Run the same test logic with several input values to keep tests readable and avoid repetition. |
| Boundary and invalid-input checks | Check zero, negative IDs, numbers outside the `long` range, blank titles and other rejected inputs. |
| Exception testing | Check that invalid operations throw the expected exception and leave stored data unchanged where relevant. |

`CatalogErrorsTest` starts a real local HTTP server with a mocked database connection
provider. It checks error codes, correlation IDs and health responses without
PostgreSQL. It tests HTTP components together, even though its `*Test` name makes
it run during `mvn test`.

JUnit and Mockito are covered in the testing material. Testcontainers is an
additional tool required by the project brief. Failsafe separates database
integration tests from the tests that can run without Docker.

### Docker layout and startup

Each runnable service keeps `Dockerfile` and `.dockerignore` beside its `pom.xml`,
following the lab's application-folder layout. Root `compose.yaml` connects the
services and their databases. No separate `docker/` folder is needed.

| File or setting | What it does |
|---|---|
| `catalog-service/Dockerfile` | Uses Java 17, copies the packaged Catalog JAR and runtime libraries, exposes port 8081 and starts `CatalogApplication`. |
| `inventory-service/Dockerfile` | Uses the same structure to start `InventoryApplication` on port 8082. |
| Each `.dockerignore` | Includes only the service JAR and runtime dependency JARs in its Docker build context. |
| Maven `finalName` | Gives the packaged JAR a stable service name, such as `catalog-service.jar`. |
| Maven dependency plugin | Copies compile/runtime libraries to `target/dependency` during `prepare-package`; excludes test libraries. |
| Root `compose.yaml` | Builds service images and starts Catalog/PostgreSQL and Inventory/MySQL with separate credentials, schemas and volumes. |
| `depends_on` and health checks | Wait for database readiness before starting each service. Check each application's `/health` over HTTP. |
| `.env.example` | Lists the local configuration variables. Copy it to ignored `.env` and choose passwords. |
| Named volumes | Preserve container database records when containers stop or are recreated. PostgreSQL 18 uses `/var/lib/postgresql`; MySQL uses `/var/lib/mysql`. |

The Dockerfiles use the lab's `FROM`, `WORKDIR`, `RUN`, `COPY`, `EXPOSE` and `CMD`
instructions, adapted from Python to Java. `EXPOSE` describes the container port;
Compose's `ports` setting publishes it on the host. Compose, database volumes and
readiness checks extend the single-application lab for this microservices project.

Run `mvn -pl catalog-service,inventory-service -am package` before
`docker compose up --build --wait`. The Java command uses `-cp app.jar:lib/*` so
Gson and the JDBC driver are available at runtime. Container database hostnames
are Compose service names; they do not point to your local PostgreSQL database.
Schema scripts initialize empty volumes once; later structure changes need
migrations. Testcontainers remains independent of these Compose databases.

Catalog and Inventory currently run in Compose. Gateway now has a local startup
application; its Dockerfile and Compose service are a separate step. Auth and
Order still need runnable entry points. JavaFX stays outside Docker.

Verified both image builds and all four container health checks in a separate
temporary Compose project. Catalog create/read/search and Inventory stock
write/read succeeded. Stopping PostgreSQL produced correlated 503 responses.
Records in both databases survived `down` followed by `up`. The temporary test
containers and volumes were removed afterward.

## Inventory: stock and reservation model

Inventory tracks how many copies of each book exist and holds copies for an order during checkout. The model and service were written and tested first, with no database and no HTTP.

### Models

| Class | What it holds | Rules |
| --- | --- | --- |
| `StockItem` | `bookId`, `onHand`, `held` | Immutable. `available()` returns `onHand - held`. |
| `StockRequest` | One reservation line: `bookId` and `quantity` | Rejects a book ID or quantity of zero or less. |
| `Reservation` | `orderId`, its `StockRequest` lines and a `Status` | `Status` is `HELD`, `CONFIRMED` or `RELEASED`. The constructor rejects a nonpositive order ID and an empty line list. `confirm()` and `release()` work only from `HELD` and return a new `Reservation`; otherwise they throw `InvalidTransitionException`. |

The stock numbers move like this for book 42 with 5 copies.

| Step | onHand | held | available |
| --- | --- | --- | --- |
| Start | 5 | 0 | 5 |
| Reserve 2 | 5 | 2 | 3 |
| Confirm | 3 | 0 | 3 |
| Or release instead | 5 | 0 | 5 |

### Service and repository methods

| `InventoryService` method | Repository method | What they do |
| --- | --- | --- |
| `getStock(bookId)` | `StockRepository.findStock(bookId)` | The repository returns `null` for an unknown book. The service throws `StockNotFoundException`. |
| `updateStock(bookId, onHand)` | `StockRepository.updateStock(bookId, onHand)` | The service rejects a negative count. The repository creates the row or replaces `onHand` while keeping `held`. |
| `reserve(orderId, lines)` | `ReservationRepository.reserve(orderId, lines)` | The service rejects a nonpositive order ID, an empty list and the same book twice. The repository holds every line or none. |
| `confirmReservation(orderId)` | `ReservationRepository.confirm(orderId)` | Moves a `HELD` reservation to `CONFIRMED` and removes the copies from stock. |
| `releaseReservation(orderId)` | `ReservationRepository.release(orderId)` | Moves a `HELD` reservation to `RELEASED` and makes the copies available again. |

### Exceptions

| Exception | When |
| --- | --- |
| `StockNotFoundException` | No stock row exists for the book. |
| `OutOfStockException` | A line asks for more copies than are available. |
| `DuplicateReservationException` | The order already has a reservation. |
| `ReservationNotFoundException` | No reservation exists for the order. |
| `InvalidTransitionException` | Confirm or release on a reservation that is not `HELD`. |
| `ForbiddenException` | An admin route is called without `X-User-Role: ADMIN`. |

### Unit tests

`InventoryServiceTest` runs the service against `InMemoryInventoryRepository`, a hand-written fake that implements both repository interfaces with maps. It checks every line first and only then writes, so a shortage changes nothing.

| Test | What it proves |
| --- | --- |
| `rejectsInvalidQuantity` | A quantity of zero or less is rejected. |
| `shortageHoldsNothing` | One short line leaves every book's stock unchanged. |
| `twoBookReservationHoldsBoth` | All lines of one order are held together. |
| `confirmConsumesHeldStock` | Confirm lowers `onHand` and `held`. |
| `releaseRestoresAvailability` | Release returns the held copies. |
| `confirmTwiceThrows` | A confirmed reservation cannot be confirmed again. |
| `duplicateBookRejected` | The same book twice in one request is rejected. |
| `sameOrderTwiceConflicts` | A second reservation for the same order is rejected. |

### Design decisions

- **No Builder for `StockItem`.** It has three required fields, so a constructor is simpler (KISS, YAGNI).
- **Two repository interfaces, one implementation.** `StockRepository` and `ReservationRepository` keep the interfaces small (Interface Segregation). One class implements both so a reservation and its stock change can share one transaction.
- **Dependency Inversion.** `InventoryService` receives both repositories through its constructor and never creates them.

## Inventory: MySQL persistence

[`MySqlInventoryRepository`](../inventory-service/src/main/java/com/bookstore/inventory/repository/MySqlInventoryRepository.java) implements both repository interfaces with JDBC and a `DataSource`.

### Schema

[`inventory-service/src/main/resources/db/schema.sql`](../inventory-service/src/main/resources/db/schema.sql)

| Table | Columns and rules |
| --- | --- |
| `stock` | `book_id` primary key, `on_hand`, `held`. `CHECK (held >= 0)` and `CHECK (on_hand >= held)`. |
| `reservations` | Generated `id`, `order_id` `UNIQUE`, `status` `ENUM('HELD','CONFIRMED','RELEASED')`. |
| `reservation_items` | `reservation_id` and `book_id` as a composite primary key, `quantity > 0`, foreign keys to `reservations` and `stock`. |

The checks repeat the Java rules in the database as a second safety net.

### Repository methods

| Method | What it does |
| --- | --- |
| `findStock(bookId)` | Reads one row. Returns `null` when the book has no stock row. |
| `updateStock(bookId, onHand)` | `INSERT … ON DUPLICATE KEY UPDATE on_hand = ?` creates the row or changes `on_hand` and keeps `held`. MySQL error 3819 (a failed `CHECK`, for example `on_hand` below `held`) becomes `IllegalArgumentException`. |
| `reserve(orderId, requests)` | One transaction: insert the reservation, then for each line run the guarded update and insert the line. Commits at the end and rolls back on any error. MySQL error 1062 (duplicate `order_id`) becomes `DuplicateReservationException`. |
| `confirm(orderId)` / `release(orderId)` | Both call `finish(orderId, status)`. One transaction changes the status only if it is `HELD`, reads the lines, then adjusts stock. |

### The guarded update

```sql
UPDATE stock SET held = held + ?
WHERE book_id = ? AND on_hand - held >= ?
```

The row changes only if enough copies are available. When zero rows change, `stockExists()` tells a missing book (`StockNotFoundException`) from a shortage (`OutOfStockException`). MySQL locks the row during the update, so when two orders race for the last copy, the second one sees zero rows changed. Confirm and release use the same idea with `WHERE status = 'HELD'`, and the status changes before the stock does.

### Private helpers

| Method | What it does |
| --- | --- |
| `mapStock()` | Builds a `StockItem` from one row. |
| `insertReservation()` | Inserts the reservation and returns its generated ID with `getGeneratedKeys()`. |
| `holdLine()` | Runs the guarded update for one line and throws the right exception when no row changed. |
| `stockExists()` | Checks whether a stock row exists for a book. |
| `insertItem()` | Inserts one reservation line. |
| `finish()` | Shared transaction for confirm and release (DRY). |
| `changeStatus()` | Updates the status only from `HELD`. Tells an unknown order (`ReservationNotFoundException`) from a wrong status (`InvalidTransitionException`). |
| `reservationExists()` | Checks whether the order has a reservation. |
| `findItems()` | Reads the lines of a reservation. |
| `adjustForFinish()` | Confirm lowers `on_hand` and `held`. Release lowers only `held`. |

### Repository integration tests

`InventoryRepositoryIT` runs 14 tests against MySQL 8 in a Testcontainer, with the schema applied at startup. Each test uses its own book and order IDs because the database is shared by the class.

`updateAndFind`, `updateExistingRow`, `negativeStockRejected`, `missingBookReturnNull`, `reserveHoldsStock`, `shortageRollsBackAllLines`, `sameOrderTwiceConfilicts`, `updateKeepHeld`, `updateBeloHeldRejected`, `confirmConsumesStock`, `releaseRestoresAvailability`, `confirmTwiceConflicts`, `confirmUnknownOrder`, `twoOrdersCannotReserveLastCopy`.

`twoOrdersCannotReserveLastCopy` starts two threads together with a `CountDownLatch`. Both try to reserve the last copy. Exactly one succeeds and `held` ends at 1.

## Inventory: HTTP API

### Routes

| Method and path | Body | Success |
| --- | --- | --- |
| `GET /admin/stock/{bookId}` | none, needs `X-User-Role: ADMIN` | `200 {bookId, onHand, available}` |
| `PUT /admin/stock/{bookId}` | `{onHand}`, needs `X-User-Role: ADMIN` | `200 {bookId, onHand, available}` |
| `POST /internal/reservations` | `{orderId, items: [{bookId, quantity}]}` | `200 {orderId, status: "HELD"}` |
| `PUT /internal/reservations/{orderId}/confirm` | none | `200 {orderId, status: "CONFIRMED"}` |
| `PUT /internal/reservations/{orderId}/release` | none | `200 {orderId, status: "RELEASED"}` |
| `GET /health` | none | `200` when MySQL answers, otherwise `503` |

### Files

| File | What it does |
| --- | --- |
| `InventoryHandler` | Routes the request by method and path, reads JSON with Gson, calls `InventoryService`, writes JSON. Reads `X-Correlation-Id` or creates a UUID and returns it on every response. |
| `StockUpdateRequest`, `ReservationRequest` (+ `Item`) | Records for request bodies. |
| `StockResponse`, `ReservationResponse`, `ErrorResponse` | Records for response bodies. |
| `InventoryApplication` | Composition root. `main()` builds a `MysqlDataSource` from `DB_URL`, `DB_USER`, `DB_PASSWORD` and starts on `PORT` (default 8082). `start(DataSource, port)` wires repository → service → handler and returns the `HttpServer`, so tests can start it on port 0. |

The records are kept separate from the domain classes. Gson does not call constructors, so the handler builds the domain objects itself and their validation runs. The JSON shape also differs from the model (`available` instead of `held`), and the contract with Order stays stable if the model changes.

### Errors

Every error returns `{code, message, correlationId}`. `sendError()` maps exceptions in one place.

| Exception | Status and code |
| --- | --- |
| `ForbiddenException` | `403 FORBIDDEN` |
| `StockNotFoundException` | `404 STOCK_NOT_FOUND` |
| `ReservationNotFoundException` | `404 RESERVATION_NOT_FOUND` |
| `OutOfStockException` | `409 OUT_OF_STOCK` |
| `DuplicateReservationException` | `409 DUPLICATE_ID` |
| `InvalidTransitionException` | `409 CONFLICT` |
| `IllegalArgumentException`, `JsonParseException` | `400 INVALID_INPUT`. A non-numeric ID in the path is a `NumberFormatException`, which is an `IllegalArgumentException`. |
| Anything else | `503 SERVICE_UNAVAILABLE` |

### Contract tests

`InventoryContractIT` starts the real application on a free port against a MySQL Testcontainer and sends real HTTP requests. It checks the `code` field rather than the message text, because the code is the contract. Each test uses its own book and order IDs.

`putThenGetStock`, `stockWithoutAdminForbidden`, `unknownStockNotFound`, `reserveHolds`, `shortageOutOfStock`, `sameOrderTwiceDuplicate`, `confirmThenConfirmAgain`, `confirmUnknownOrderNotFound`.

The routes were also checked by hand with `curl` against MySQL in Docker. The Inventory work was merged into `main` through pull request #1.

## Order: cart and order models

### Cart

| Class | What it does |
| --- | --- |
| `CartItem` | Immutable line: `bookId` and `quantity`, both positive. `withQuantity()` returns a new item. |
| `Cart` | Belongs to one `customerId`. Stores lines in a `LinkedHashMap` keyed by book ID, so a book appears once and lines keep the order they were added in. |

| `Cart` method | What it does |
| --- | --- |
| `addItem(bookId, quantity)` | Validates the line first, then `Map.merge` adds it or increases the quantity of the existing line. |
| `updateQuantity(bookId, quantity)` | Replaces the quantity. The book must already be in the cart, and zero is rejected. |
| `removeItem(bookId)` | Removes the line. Throws if the book is not in the cart. |
| `getItems()` | Returns `List.copyOf(...)`, a read-only copy, so every change goes through the methods above. |

The cart stores no prices. The order takes the price from Catalog at checkout.

### Order

| Class | What it does |
| --- | --- |
| `OrderLine` | Immutable snapshot of a bought book: `bookId`, `title`, `unitPriceInCentimes`, `quantity`. `totalInCentimes()` multiplies price by quantity. |
| `OrderStatus` | `PENDING`, `RESERVED`, `CONFIRMED`, `FAILED`, `OUTCOME_UNKNOWN`. |
| `Order` | `id`, `customerId`, read-only lines, status, payment reference and failure reason. Rejects an empty order, a null line and the same book twice. `totalInCentimes()` adds the line totals. `isOwnedBy()` checks the customer. |

Title and price are copied into `OrderLine` when the order is placed, so the history stays correct if Catalog later changes them. Prices are whole centimes, like Catalog's `Book`.

### Status transitions

| Method | Allowed from | Moves to |
| --- | --- | --- |
| `markReserved()` | `PENDING` | `RESERVED` |
| `markConfirmed(paymentReference)` | `RESERVED`, `OUTCOME_UNKNOWN` | `CONFIRMED` (needs a payment reference) |
| `markFailed(reason)` | `PENDING`, `RESERVED`, `OUTCOME_UNKNOWN` | `FAILED` (needs a reason) |
| `markOutcomeUnknown()` | `PENDING`, `RESERVED` | `OUTCOME_UNKNOWN` |

`CONFIRMED` and `FAILED` are final. Every move goes through the private `moveTo(next, allowedFrom...)`, which throws `InvalidTransitionException` otherwise. An order therefore cannot be confirmed without a reservation and a payment reference. `OUTCOME_UNKNOWN` represents a timeout, matching the contract's `CHECKOUT_OUTCOME_UNKNOWN`. `Order.restore(...)` rebuilds a saved order with its stored status and is used only by the repository.

### Model tests

| Test class | Count | What it covers |
| --- | --- | --- |
| `CartTest` | 13 | Merging repeated books, kept order, quantity rules, update and remove, read-only items. Rejected calls leave the cart unchanged. |
| `OrderTest` | 22 | Creation rules, price snapshot and totals, protected lines, ownership, every valid and invalid transition, final states, `restore`. |

## Order: repositories and services

### Repository interfaces

| Interface | Methods |
| --- | --- |
| `CartRepository` | `findByCustomer(customerId)` returns `Optional<Cart>`, `save(cart)` replaces the stored cart, `delete(customerId)`. |
| `OrderRepository` | `nextId()`, `create(order)`, `updateStatus(order)`, `findById(orderId)` returning `Optional<Order>`, `findByCustomer(customerId)` and `findAll()`, both newest first. |

Every cart method takes the customer ID, so no method can reach another customer's cart. `nextId()` exists because checkout needs the order ID before it calls Inventory, where reservations are keyed by order ID. `updateStatus()` is separate from `create()` because checkout saves its progress several times while the lines never change.

### CartService

`CartService` receives a `CartRepository` and a `CatalogClient` through its constructor.

| Method | What it does |
| --- | --- |
| `getCart(customerId)` | Returns the saved cart or a new empty one. |
| `addItem(customerId, bookId, quantity)` | Asks `CatalogClient.findBook()` whether the book exists, otherwise throws `BookNotFoundException`. Adds the line and saves. |
| `updateQuantity(customerId, bookId, quantity)` | Changes the line and saves. |
| `removeItem(customerId, bookId)` | Removes the line and saves. |

`CatalogClient` returns `CatalogBook(bookId, title, priceInCentimes)`. Only the interface exists so far; the HTTP adapter comes later.

### OrderQueryService

`OrderQueryService` receives an `OrderRepository`. The caller is an `AuthenticatedUser(userId, admin)`.

| Method | What it does |
| --- | --- |
| `history(user)` | The user's own orders, newest first. |
| `findOrder(user, orderId)` | One order for its owner or an admin. Another customer's order gives `OrderNotFoundException`, the same as a missing one, so order IDs cannot be probed. |
| `allOrders(user)` | Every order for admins. Others get `ForbiddenException`. |

### Service tests

| Test class | Count | Test doubles |
| --- | --- | --- |
| `CartServiceTest` | 10 | `InMemoryCartRepository` stores copies of carts, so a service that forgets `save()` fails its tests. `FakeCatalogClient` knows a fixed set of books. |
| `OrderQueryServiceTest` | 10 | `InMemoryOrderRepository` hands out IDs from a counter and sorts newest first, like the database. |

## Order: PostgreSQL persistence

### Schema

[`order-service/src/main/resources/db/schema.sql`](../order-service/src/main/resources/db/schema.sql)

| Table or object | Columns and rules |
| --- | --- |
| `carts` | `customer_id` primary key. |
| `cart_items` | `customer_id` and `book_id` as primary key, `quantity > 0`, `position` for line order. Deleted with the cart (`ON DELETE CASCADE`). |
| `order_id_seq` | Sequence that hands out order IDs. |
| `orders` | `id`, `customer_id`, `status` limited to the five statuses, `payment_reference`, `failure_reason`. `CONFIRMED` requires a payment reference and `FAILED` requires a reason. Index on `(customer_id, id DESC)` for history. |
| `order_lines` | `order_id` and `book_id` as primary key, non-blank `title`, `unit_price_in_centimes >= 0`, `quantity > 0`, `position`. |

SQL returns rows in no fixed order, so `position` stores the order of lines explicitly.

### Repositories

| Class and method | What it does |
| --- | --- |
| `PostgreSqlCartRepository.findByCustomer()` | One `LEFT JOIN` query. No cart row gives an empty `Optional`; a cart with no lines gives an empty `Cart`. |
| `PostgreSqlCartRepository.save()` | One transaction: insert the cart row if missing, lock it with `SELECT … FOR UPDATE`, delete the old lines, insert the new ones as a batch. The lock stops two saves for the same customer from mixing their lines. |
| `PostgreSqlCartRepository.delete()` | Deletes the cart; its lines go with it. |
| `PostgreSqlOrderRepository.nextId()` | `SELECT nextval('order_id_seq')`, unique even when checkouts run at the same time. |
| `PostgreSqlOrderRepository.create()` | One transaction for the order row and its lines. A duplicate ID (SQL state `23505`) becomes `IllegalStateException`. |
| `PostgreSqlOrderRepository.updateStatus()` | Saves status, payment reference and failure reason. Throws if the order does not exist. |
| `findById()`, `findByCustomer()`, `findAll()` | Share `load()`, one join of `orders` and `order_lines`. `mapOrders()` groups the rows by order ID and calls `Order.restore()`. |

Both classes take a `DataSource`, like Inventory, so tests and the application can supply their own.

### Repository integration tests

`OrderTestDatabase` starts PostgreSQL 18 in a Testcontainer with the schema, and before each test it empties the tables and restarts the sequence, so tests never depend on each other.

| Test class | Tests |
| --- | --- |
| `PostgreSqlCartRepositoryIT` | `missingCartIsEmpty`, `saveAndFindKeepsItemsInOrder`, `saveReplacesPreviousItems`, `emptyCartIsKeptAndEmpty`, `deleteRemovesCart`, `customersHaveSeparateCarts` |
| `PostgreSqlOrderRepositoryIT` | `nextIdIsUnique`, `createAndFindKeepsLinesAndSnapshot`, `unknownOrderIsEmpty`, `confirmedProgressSurvivesReload`, `failureReasonSurvivesReload`, `historyShowsOnlyOwnOrdersNewestFirst`, `findAllListsEveryOrderNewestFirst`, `sameOrderTwiceRejected`, `updatingUnknownOrderRejected` |

## Order: checkout

Checkout turns a customer's cart into an order: it reserves stock in Inventory, asks the simulated Payment service to charge, and confirms only when both succeed. It was built test first, in three commits.

| Commit | Step | Result |
| --- | --- | --- |
| `388249f` | Red: client interfaces, fakes, 9 tests, `checkout()` only throws `UnsupportedOperationException` | 9 tests: 3 failures, 6 errors |
| `57ce8c3` | Green: `CheckoutService` implemented | 9 of 9 pass, order-service 64 of 64 |
| `26068dc` | Uncertain failures: 8 new tests written first, then the code | Red: 5 of 8 failed (3 already passed). Green: 17 of 17, order-service 73 of 73 |

### Remote service interfaces

| Type | Content |
| --- | --- |
| `InventoryClient` | `reserve(orderId, lines)` returns a `ReservationStatus`; `confirm(orderId)`; `release(orderId)`. |
| `ReservationStatus` | `RESERVED`, `OUT_OF_STOCK`, `UNKNOWN`. |
| `PaymentClient` | `pay(orderId, amountInCentimes)` returns a `PaymentResult`. |
| `PaymentResult` | Record of `PaymentStatus` (`APPROVED`, `REFUSED`, `UNKNOWN`) and a reference. An approved payment must have a reference. Factories `approved(ref)`, `refused()`, `unknown()`. |

Every outcome has three values: success, refused and unknown. A timeout is reported as unknown, never as refused, because the remote side may have done the work.

The order ID is the key for every remote call. Inventory accepts one reservation per order ID, and Payment must return the same result when the same order ID is paid again, so a retry never reserves or charges twice.

### CheckoutService

`CheckoutService` receives `CartRepository`, `OrderRepository`, `CatalogClient`, `InventoryClient` and `PaymentClient` through its constructor. `checkout(customerId)` returns the `Order` with its final status.

| Step | What happens |
| --- | --- |
| 1 | Missing or empty cart gives `EmptyCartException`. |
| 2 | A customer with a PENDING, RESERVED or OUTCOME_UNKNOWN order gets `CheckoutInProgressException`. |
| 3 | `priceLines()` builds the lines with Catalog's titles and prices, not values from the client. An unknown book gives `BookNotFoundException`. |
| 4 | The order gets its ID from `nextId()` and is saved as PENDING. |
| 5 | `reserve()`: OUT_OF_STOCK makes the order FAILED, UNKNOWN makes it OUTCOME_UNKNOWN, RESERVED is saved. |
| 6 | `pay()`: REFUSED releases the stock and makes the order FAILED. UNKNOWN makes it OUTCOME_UNKNOWN, with no release and no second attempt. |
| 7 | APPROVED: Inventory confirms the stock, the order becomes CONFIRMED with the payment reference, and the cart is deleted. |

Every status change is saved at once with `updateStatus()`, so the database always shows how far a checkout got. The helpers `fail()` and `markUnknown()` change and save the status together, so no step can forget the save.

### Uncertain failures

Client adapters throw `ServiceUnavailableException` when a service cannot be reached or does not answer in time. `CheckoutService` catches only this exception, so real bugs still surface.

| Situation | Result |
| --- | --- |
| Catalog unavailable while pricing | The exception propagates; no order, no reservation. |
| Inventory unavailable during reserve | OUTCOME_UNKNOWN; payment is never called. |
| Payment unavailable or timed out | OUTCOME_UNKNOWN; payment is not repeated, stock is not released. |
| Payment approved but Inventory confirm fails | OUTCOME_UNKNOWN; the cart is kept. |
| Payment refused and release fails | FAILED with "Payment refused. Stock release pending." |
| Order status cannot be saved | The exception propagates and checkout stops before payment. |
| Customer already has an unfinished order | `CheckoutInProgressException`, which prevents a second charge. |

`Order.isUnresolved()` is true for PENDING, RESERVED and OUTCOME_UNKNOWN. The full rules are in [`design-decisions.md`](design-decisions.md) under "Checkout failure rules". Resolving OUTCOME_UNKNOWN orders, for example by asking Payment again with the same order ID, is left to a later recovery step.

### Checkout tests

`CheckoutServiceTest` has 17 tests. `OrderTest` gained `unresolvedUntilConfirmedOrFailed`.

| Group | Tests |
| --- | --- |
| Cart and prices | `emptyCartIsRejected`, `missingCartIsRejected`, `unknownBookIsRejected`, `usesCatalogPrices` |
| Main outcomes | `shortageSkipsPayment`, `refusedPaymentReleasesStock`, `successConfirmsAndClearsCart`, `unknownReservationIsNotSuccess`, `paymentTimeoutDoesNotReportSuccess` |
| Uncertain failures | `catalogDownCreatesNoOrder`, `inventoryDownDuringReserveIsUnknown`, `paymentDownIsUnknownAndNotRetried`, `confirmFailureAfterPaymentIsUnknown`, `releaseFailureStillReportsRefusal`, `saveFailureAfterReserveStopsBeforePayment` |
| Repeated checkout | `unresolvedOrderBlocksNewCheckout`, `failedOrderAllowsNewCheckout` |

| Test double | Role |
| --- | --- |
| `FakeInventoryClient` | Returns the chosen `ReservationStatus` and records reserved, confirmed and released order IDs. Switches `reserveDown`, `confirmDown`, `releaseDown` simulate an outage. |
| `FakePaymentClient` | Returns the chosen `PaymentResult`, counts `calls` and keeps `lastAmount`. Switch `down` simulates an outage. |
| `FakeCatalogClient` | Gained a `down` switch. |
| `InMemoryOrderRepository` | Now stores copies through `Order.restore()`, like the database, so a checkout that forgets `updateStatus()` fails its tests. |

The payment and inventory fakes are spies: they record how they were called, so tests can check that payment never happens after a stock refusal and is never repeated after a timeout.

## Order: HTTP service and contracts

This work connects Order to the other services over HTTP, adds the simulated Payment endpoint, exposes carts and orders through an HTTP API, and starts Order as a service. The clients, Payment and the handlers were built test first.

| Commit | Step | Result |
| --- | --- | --- |
| `8aa39b0` | Red: WireMock tests for the three HTTP clients, empty clients | 23 new tests fail, the other 73 pass |
| `9ce1ad7` | Green: `JsonHttp` and the three clients | order-service 96 of 96 |
| `3230f97` | Red: simulated Payment service and endpoint tests | 21 new tests fail, the other 96 pass |
| `cec36d1` | Green: `SimulatedPaymentService`, `PaymentHandler`, `ErrorResponse` | 117 of 117 |
| `a890e8e` | Red: Cart and Order handler tests, empty handlers | 39 new tests fail, the other 117 pass |
| `0eb508e` | Green: shared handler base, Cart and Order handlers | 156 of 156 |
| `ddd0f35` | `OrderApplication`, `OrderConfig`, health check, application integration test | 165 unit tests, 20 integration tests |
| `0845c1e` | Shared Inventory contracts, consumer test and provider verification | Consumer 8 of 8, provider 7 of 7 |
| `db10470` | More timeout margin in the client tests | Fixes a failure when the first request of a run was slow |

### HTTP clients

Each client is an Adapter: it turns an HTTP answer into the type its interface expects. All three take an `HttpClient`, a base URL and a timeout through the constructor.

| Class | Request | Result |
| --- | --- | --- |
| `HttpCatalogClient` | `GET /books/{id}` | 200 gives a `CatalogBook` built from `id`, `title` and `priceInCentimes`; 404 gives `Optional.empty()`. |
| `HttpInventoryClient` | `POST /internal/reservations`, `PUT /internal/reservations/{id}/confirm` and `/release` | 200 gives `RESERVED`; the codes `OUT_OF_STOCK` and `STOCK_NOT_FOUND` give `OUT_OF_STOCK`; confirm and release need 200. |
| `HttpPaymentClient` | `POST /internal/payments` | `APPROVED` with a reference or `REFUSED`. |
| `JsonHttp` | Shared by the three clients | Builds requests with the timeout, writes and reads JSON, and turns timeouts, broken connections, unexpected statuses and unreadable answers into `ServiceUnavailableException`. |

The request and response records are private inside each client, so the other services' JSON shapes do not spread through Order. Tests use WireMock as a fake server, including slow answers and broken connections.

### Simulated Payment

| Class | Responsibility |
| --- | --- |
| `SimulatedPaymentService` | Approves amounts up to a limit with reference `PAY-{orderId}` and refuses larger amounts. The first answer for an order ID is stored in a `ConcurrentHashMap` with `computeIfAbsent`, so the same order always gets the same answer, even when two requests arrive together. |
| `PaymentHandler` | `POST /internal/payments` with `{orderId, amountInCentimes}`. 200 with the result, 400 `INVALID_INPUT`, 404 for another path, 405 for another method. |
| `ErrorResponse` | `{code, message, correlationId}`, the same error shape as Inventory. |

Answers are kept in memory, which is enough for a simulation. The limit comes from configuration, so demos and tests can force a refusal.

### Cart and Order API

| Request | Success | Errors |
| --- | --- | --- |
| `GET /cart` | 200 `{customerId, items}` | |
| `POST /cart/items` `{bookId, quantity}` | 200 with the cart | 400, 404 `BOOK_NOT_FOUND`, 503 |
| `PUT /cart/items/{bookId}` `{quantity}` | 200 with the cart | 400 |
| `DELETE /cart/items/{bookId}` | 200 with the cart | |
| `POST /orders` | 201 CONFIRMED or FAILED with `Location`, 202 OUTCOME_UNKNOWN | 409 `EMPTY_CART`, 409 `CHECKOUT_IN_PROGRESS`, 503 |
| `GET /orders`, `GET /orders/{id}` | 200 | 404 `ORDER_NOT_FOUND`, also for another customer's order |
| `GET /admin/orders` | 200 for an admin | 403 `FORBIDDEN` |

Every route returns 401 `UNAUTHORIZED` when `X-User-Id` or `X-User-Role` is missing or invalid. The customer always comes from these Gateway headers, never from the JSON body. A FAILED order gets 201 because it was created and appears in the history; OUTCOME_UNKNOWN gets 202 because the result is not final.

| Class | Responsibility |
| --- | --- |
| `JsonHandler` | Template Method: the final `handle()` runs `route()` and turns any exception into an `ErrorResponse`, so no handler can skip error handling. |
| `JsonExchange` | Reads the JSON body, sends JSON, and keeps the correlation ID. |
| `IdentityHeaders` | Builds an `AuthenticatedUser` from the Gateway headers or throws `UnauthorizedException`. |
| `ApiError` | Maps each exception to one status and code in a single place. |
| `CartHandler`, `OrderHandler` | Match the path, call `CartService`, `CheckoutService` or `OrderQueryService`, and send the response. |
| `AddCartItemRequest`, `UpdateQuantityRequest` | Request records with `Long` and `Integer` fields, so a missing field is `null` and `validate()` rejects it. |
| `CartResponse`, `OrderResponse` | Response records built with `from(...)`, so domain classes are never serialized directly. |

### Starting Order

| Class | Responsibility |
| --- | --- |
| `OrderConfig` | Reads `ORDER_PORT` (8084), `CATALOG_URL`, `INVENTORY_URL`, `PAYMENT_URL`, `PAYMENT_REFUSE_ABOVE_CENTIMES` and `REMOTE_TIMEOUT_MS`, with defaults and validation. Without `PAYMENT_URL`, Order calls its own Payment endpoint. |
| `OrderApplication` | Composition root: creates the PostgreSQL repositories, HTTP clients, services and handlers, and registers `/cart`, `/orders`, `/admin/orders`, `/internal/payments`, `/health` and a JSON 404 for any other path. |
| `HealthHandler` | `GET /health` gives 200 `UP` when the database answers, 503 `DOWN` otherwise. |
| `NotFoundHandler` | JSON 404 for unknown routes. |

The server uses a pool of 16 threads. With the default single thread, a checkout that calls the Payment endpoint on the same server would wait for itself forever.

`OrderApplicationIT` starts the real application with PostgreSQL and WireMock for Catalog and Inventory. It checks the health endpoint, a full purchase, a refused payment that releases stock, Inventory being down (202), and an unknown route.

### Inventory contracts

`contracts/inventory-api/mappings/` holds seven WireMock files. Each file has a request, the expected response, and a `metadata.given` block with the stock and reservations that must exist first.

| Contract | Inventory answers | Order's client returns |
| --- | --- | --- |
| `reserve-held` | 200 `HELD` | `RESERVED` |
| `reserve-out-of-stock` | 409 `OUT_OF_STOCK` | `OUT_OF_STOCK` |
| `reserve-unknown-book` | 404 `STOCK_NOT_FOUND` | `OUT_OF_STOCK` |
| `reserve-same-order-twice` | 409 `DUPLICATE_ID` | `ServiceUnavailableException`, so the order becomes OUTCOME_UNKNOWN |
| `confirm-held` | 200 `CONFIRMED` | no exception |
| `release-held` | 200 `RELEASED` | no exception |
| `confirm-unknown-order` | 404 `RESERVATION_NOT_FOUND` | `ServiceUnavailableException` |

| Test | Side | What it proves |
| --- | --- | --- |
| `InventoryConsumerContractTest` | Order | WireMock serves the files, and the real `HttpInventoryClient` understands each answer. Every file is loaded and no request misses a contract. |
| `InventoryProviderContractIT` | Inventory | For each file, the database is emptied, the `given` state is created through Inventory's API, and the real Inventory with MySQL returns the expected status and fields. |

If Inventory changes an answer, the provider test fails; if the client changes what it expects, the consumer test fails.

### HTTP service and contract tests

| Test class | Tests |
| --- | --- |
| `HttpCatalogClientTest`, `HttpInventoryClientTest`, `HttpPaymentClientTest` | 5, 12 and 6 |
| `SimulatedPaymentServiceTest`, `PaymentHandlerTest` | 9 and 12, including `paymentClientUnderstandsTheSimulator`, which runs the real client against the real handler |
| `CartHandlerTest`, `OrderHandlerTest` | 20 and 19, run against a real `HttpServer` through the `ApiServer` test helper |
| `OrderConfigTest`, `InventoryConsumerContractTest` | 9 and 8 |
| `OrderApplicationIT`, `InventoryProviderContractIT` | 5 and 7 |

The handler tests reuse the service fakes, which were made public for that.

## JavaFX: cart, checkout, orders and stock

This work adds the customer and admin screens that use Order and Inventory: cart, checkout, order history, all orders and stock. They follow the structure Youness set up in `bookstore-client`: a View owns the controls, a Controller wires the actions, and controllers depend on API interfaces. Every request goes through the Gateway.

| Commit | Step | Result |
| --- | --- | --- |
| `39452eb` | Order and Inventory API wrappers | 18 new tests, client 126 of 126 |
| `bbc25e7` | `CartViewModel`, and a fix for the null check in the response records | 7 new tests, 133 of 133 |
| `99c849f` | `CheckoutOutcome` | 14 new tests, 147 of 147 |
| `bec3769` | Cart, checkout, orders and stock screens | 16 new tests, 163 of 163 |
| `fc5a07f` | Screens connected to `Navigator` and the catalogue | 163 of 163 |
| `a8e8d44` | Merge with Youness's automatic token renewal | Conflicts in `BookstoreApplication` and `Navigator` resolved by keeping both sides. 176 of 176 |
| `077e10f` | The new screens renew tokens automatically | 176 of 176 |

### API wrappers

| Interface | Methods | Used by |
| --- | --- | --- |
| `CartClient` | `getCart`, `addToCart`, `updateQuantity`, `removeFromCart` | catalogue menu, cart screen |
| `OrderClient` | `checkout`, `history`, `findOrder`, `allOrders` | checkout, order history, all orders |
| `StockClient` | `getStock`, `updateStock` | admin stock |

`OrderApi` implements `CartClient` and `OrderClient`, because both talk to Order; each controller still sees only the methods it needs. `InventoryApi` implements `StockClient`. Both use the shared `GatewayClient`. `ApiArguments` rejects a missing token, a non-positive ID or quantity, and a negative stock before anything is sent.

The response records `CartResponse`, `CartItemResponse`, `OrderResponse`, `OrderLineResponse` and `StockResponse` validate themselves when Gson creates them, for example a known status, a payment reference on a CONFIRMED order, and `available` not above `onHand`. A malformed answer becomes an `IOException` instead of wrong data on screen.

### Observable cart

`CartViewModel` holds the displayed `CartLine` rows and exposes read-only JavaFX properties: `totalInCentimes`, `formattedTotal`, `itemCount`, `empty` and `hasUnavailableBooks`. A `ListChangeListener` recalculates them whenever the lines change, and the cart and checkout screens bind their labels and buttons to them, so no screen refreshes totals by hand.

`show(cart, books)` builds the lines from Order's cart and Catalog's titles and prices. The server's cart is authoritative: after every add, update or remove the controller shows the cart that Order returned. A book that Catalog no longer has is shown as "Unavailable book #id", is left out of the total, and blocks checkout. `MadAmount` formats centimes as "12.50 MAD".

### Checkout outcomes

`CheckoutOutcome` turns what checkout returned into a kind, a title, a message and the order ID.

| Backend answer | Kind | Message |
| --- | --- | --- |
| CONFIRMED | `CONFIRMED` | Order number, total and payment reference |
| FAILED "Not enough stock." | `OUT_OF_STOCK` | Not placed, not charged, lower the quantities |
| FAILED "Payment refused…" | `PAYMENT_REFUSED` | Not paid, not charged, cart kept |
| FAILED, other reason | `FAILED` | The server's reason, not charged |
| OUTCOME_UNKNOWN, PENDING, RESERVED | `UNRESOLVED` | Not confirmed yet, do not pay again, check the order history |
| 409 `EMPTY_CART` | `EMPTY_CART` | Add books first |
| 409 `CHECKOUT_IN_PROGRESS` | `IN_PROGRESS` | A previous order is not finished |
| 404 `BOOK_NOT_FOUND` | `BOOK_UNAVAILABLE` | Remove the book |
| 401 or an expired session | `SIGNED_OUT` | Sign in again |
| 503, lost connection, anything else | `UNAVAILABLE` | Check the order history before retrying, with the correlation ID |

An unfinished order is never shown as a success. A 503 or a lost connection does not promise that no order exists, because the Gateway may give up while Order is still working, so the message sends the customer to the history. Stock and payment failures are recognised from the start of the backend's `failureReason`; a `failureCode` field in `OrderResponse` would be more robust.

### Screens

| Screen | Classes | What it does |
| --- | --- | --- |
| Cart | `CartView`, `CartController` | Title, price, quantity and line total; update quantity, remove, reload. Checkout is disabled when the cart is empty or has an unavailable book. |
| Checkout | `CheckoutView`, `CheckoutController` | Summary from the same `CartViewModel`; "Place order" shows the outcome in green, orange or red and clears the cart only when the order is CONFIRMED. |
| My orders, All orders | `OrdersView`, `OrdersController` | One view and controller for both. `forCustomer` loads `history`, `forAdmin` loads `allOrders` and adds a Customer column. |
| Stock | `AdminStockView`, `AdminStockController` | Catalog books on the left; selecting one loads its stock (on hand, available, held); saving sends the new count. A missing record shows "No stock record yet", and a count below the held copies is shown as rejected. |
| Catalogue menu | `CustomerMenuView`, `CustomerMenuController` | Quantity, "Add to cart", "My cart" and "My orders" above Youness's catalogue. |
| Admin menu | `AdminMenuView` | "Stock" and "All orders" above Youness's admin books screen. |

| Shared class | Responsibility |
| --- | --- |
| `BackgroundRunner` | Runs a request off the JavaFX thread and exposes `busyProperty()`. Buttons bind their `disable` to it, and a second request is refused while one is running, so a double click cannot place two orders. |
| `ErrorMessages` | Turns an error into a short sentence and the correlation ID, without showing technical details such as addresses. |
| `OrderViewModel` | One order row: status label, "Dune × 2, Emma × 1", total, and payment reference or failure reason. |
| `Columns` | Builds a text table column. |
| `LoginCalls` | Runs a request through Youness's `SessionTokens` for the login that opened the screen, so the access token is renewed automatically. |

### Navigation

```text
Login ─┬─ customer → Catalogue + [Add to cart | My cart | My orders]
       │               My cart → Checkout → My orders
       └─ admin → Manage books + [Stock | All orders]
```

`Navigator` receives `CartClient`, `OrderClient`, `StockClient` and `SessionTokens`, and keeps one `CartViewModel` shared by the cart and checkout screens, created again at each login. The new menus are placed around Youness's screens in a `BorderPane`, so his views are unchanged; `CatalogController` only gained `selectedBookProperty()`.

### Client tests

| Test class | Tests |
| --- | --- |
| `OrderApiTest`, `InventoryApiTest` | 12 and 6, against a local HTTP server through `ClientHttpFixture` |
| `CartViewModelTest` | 7 |
| `CheckoutOutcomeTest` | 14 |
| `OrderViewModelTest`, `ErrorMessagesTest` | 7 and 9 |

JavaFX controls cannot be created in a plain unit test, so the screens themselves are not unit tested; their logic lives in the view models and `CheckoutOutcome`, which are. The screens have not yet been used against the running stack, because the Gateway does not route to Order and Inventory yet.

## Order in Docker, purchase E2E test and CI

This work runs Order with the rest of the stack in Docker Compose, proves the required purchase scenario through the Gateway, and adds continuous integration for Order, Inventory and the full stack.

| Commit | Author | Step |
| --- | --- | --- |
| `126cf06` | Adam | Order packaging, Dockerfile, `order-db` and `order` in Compose |
| `64917fd` | Youness | Gateway routes to Order and Inventory |
| `5148187`, `fc7d428` | Youness | Order `.dockerignore`; Gateway connected to Order and Inventory in Compose |
| `c6b128b` | Adam | Purchase E2E test |
| `c7e260d` | Adam | Order, Inventory and E2E workflows |

### Order in Docker and Compose

| File | Change |
| --- | --- |
| `order-service/pom.xml` | The jar is named `order-service.jar` and the runtime libraries are copied to `target/dependency/`, like the other services. |
| `order-service/Dockerfile` | Java 17 runtime, curl for the health check, port 8084, starts `OrderApplication`. |
| `compose.yaml` | `order-db` (PostgreSQL 18, initialised with Order's `schema.sql`, its own volume) and `order` (reaches `catalog` and `inventory` by name, `/health` check). |
| `.env.example` | `ORDER_DB_PASSWORD`, `ORDER_HTTP_PORT` and `PAYMENT_REFUSE_ABOVE_CENTIMES`. |

Startup follows the health checks: each database first, then Catalog and Inventory, then Order, then the Gateway. `docker compose up --build --wait` brings all nine services to healthy.

The Gateway routes `/cart`, `/cart/items`, `/cart/items/{id}`, `/orders` and `/orders/{id}` to Order for any signed-in user, `/admin/orders` to Order and `/admin/stock/{id}` to Inventory for administrators. `/internal/...` is not routed, so reservations and payments stay private.

### Purchase E2E test

`RegisterAndBuyBooksIT` runs against the running stack.

| Step | What happens |
| --- | --- |
| Arrange | Two new books are created in Catalog and their stock is set to 5 and 3 in Inventory. |
| Register and log in | A new customer registers and logs in through the Gateway. |
| Cart | 2 copies of the first book and 1 of the second are added through the Gateway. |
| Checkout | `POST /orders` answers 201 CONFIRMED, total 33.00 MAD, with a payment reference. |
| Check | The order is in the history, the cart is empty, and stock went from 5 to 3 and from 3 to 2. |

A second test checks that `/internal/payments` and `/internal/reservations` answer 404 through the Gateway.

The books and stock are prepared directly on Catalog's and Inventory's own ports with administrator headers, because no API creates an administrator account; the customer's whole purchase goes through the Gateway. Every run uses a random suffix in emails, titles, author and category names, so the test can run again on the same databases without cleaning them. Without `E2E_GATEWAY_URL` the test is skipped, so the normal build stays green.

The scenario passed twice in a row against the local stack, and it passes in CI.

### CI workflows

| Workflow | Runs when | What it does |
| --- | --- | --- |
| `order-ci.yml` | `order-service/`, `contracts/`, the root `pom.xml` or the workflow changes | Unit, contract and PostgreSQL integration tests, then the Order image is built and the test reports are uploaded. |
| `inventory-ci.yml` | `inventory-service/`, `contracts/`, the root `pom.xml` or the workflow changes | Unit, provider contract and MySQL integration tests, then the Inventory image is built. |
| `e2e.yml` | Every push to `main`, every pull request, or by hand | Packages the services, copies `.env.example` to `.env`, starts the stack with `docker compose up --build --wait`, runs `RegisterAndBuyBooksIT`, prints the service logs on failure, and always stops the stack. |

Both service workflows include `contracts/`, so a change to a contract file tests the consumer (Order) and the provider (Inventory). On the commit that added them, Order CI, Inventory CI, E2E purchase and the full build were all green.

## Demo catalogue, admin accounts and client improvements

The first manual run of the client showed test books named like "Dune a09cecab", categories starting with "E2E", IDs in the filters, no covers, and a window that changed size on every screen. Commit `5594282` fixes these.

The odd books came from running `RegisterAndBuyBooksIT` against the local stack: the test creates its own books with a random suffix. The local databases were reset with `docker compose down --volumes`. The purchase test is best left to CI, or followed by another reset.

### Demo catalogue

| File | Content |
| --- | --- |
| `catalog-service/.../db/demo-data.sql` | 6 categories, 14 authors with birth dates and nationalities, and 14 well-known books, each with an Open Library cover link. |
| `inventory-service/.../db/demo-stock.sql` | Stock for the 14 books; Harry Potter has 0 copies, to show the out-of-stock path. |
| `compose.yaml` | Mounts both files as `02-…` init scripts after the schema. |

The rows use fixed IDs with `OVERRIDING SYSTEM VALUE`, so Inventory's stock rows match Catalog's book IDs, then `setval` moves the ID sequences to 14 so new books continue from 15. Every ISBN was checked against Open Library's record of the title before use. Compose runs init scripts only when a database volume is created, so existing data is never overwritten.

### Admin accounts

No API creates an administrator. `scripts/make-admin.ps1 -Email <address>` promotes an account that is already registered:

```sql
UPDATE users SET role = 'ADMIN' WHERE lower(email) = lower(:'email');
```

The email is passed as a psql variable and inserted with `:'email'`, which quotes it safely. The script reports whether an account was found. The user signs out and in again, because the client reads the role at login.

Passwords are stored only as PBKDF2 hashes and cannot be read back. A forgotten password on a local account is handled by deleting the user row, which removes its sessions through `ON DELETE CASCADE`, and registering again.

### Client improvements

| Problem | Change |
| --- | --- |
| IDs and birth dates in the customer filters | `NameOnly` converter on the author and category filters. The admin forms still show IDs to tell same-named authors apart. |
| Unclear quantity in the cart | The control is labelled "Copies of the selected book" and is disabled until a line is selected. |
| Dated look | One stylesheet, `styles/bookstore.css`, with no extra library: light background, rounded white tables, indigo primary buttons, larger headings from `Headings.title`, and a white top bar. |
| Window size changing on every screen | `Navigator` sets 1200×780 once (minimum 960×640) and no longer resizes, so a maximised or full-screen window stays that way. The login form is centred as a card. |
| Small covers | `CoverView` shows covers up to 240×340. |
| Slow covers | `CoverView` keeps up to 200 loaded covers in memory, and `CatalogView` preloads the covers of the listed books in the background. |

## Deployment and releases

### Deployment

Youness added image publishing and deployment:

| Commit | Change |
| --- | --- |
| `29e5c47` | Every push to `main` builds the five service images and pushes them to GitHub Container Registry, tagged with the commit ID. |
| `ca0a904`, `0214aa6` | `deploy.yml` deploys a commit of `main` only after the full build and the E2E purchase succeeded for it. Over SSH, `scripts/deploy.sh` runs `docker compose pull` and `up -d` with `compose.deploy.yaml`, checks every service's health and the Gateway, and rolls back to the previous version if one fails. |

There is no demo machine, so the SSH step failed on every push. Commit `3b74d67` adds a check: when the deployment secrets are missing, the run records "deployment skipped" and ends green after confirming that CI, E2E and all five images are in place. Adding the four secrets turns the real deployment on without other changes.

### Releases

Commits `89751a7` and `0737836` cover the two release requirements of the brief.

| Part | Change |
| --- | --- |
| Versioned images | The publish job also runs for tags like `v1.0.0` and pushes each image with the version tag as well as the commit ID. |
| `release.yml` | On a version tag, three jobs build JavaFX installers with `jpackage` (Windows `.msi`, macOS `.dmg`, Linux `.deb`), one job generates the Compose file, and a last job publishes the GitHub Release with all of them and instructions. |
| `Launcher` | A small main class that starts `BookstoreApplication`; JavaFX does not start when the class run by the installer extends `Application` itself. |
| Client `pom.xml` | Copies the client's libraries for the installer during `package`. |
| `scripts/release_compose.py` | Turns `compose.yaml` into a self-contained `docker-compose.yml`: GHCR images of the release instead of builds, only the Gateway published, and every SQL init file embedded as a Compose `config`, with `$` escaped as `$$`. |

Before the first tag, the packaged client was built locally and opened, and the generated Compose file was run alone as a separate stack: all services became healthy, the 14 demo books were served and registration worked.

The first `v1.0.0` run built the `.deb`, the `.dmg` and the Compose file, but installing WiX with Chocolatey failed on the Windows runner, so nothing was published. The workflow now downloads WiX 3.14.1's official binaries archive. The second run published the release with the three installers, `docker-compose.yml` and the environment template, and all five images exist on GHCR as `v1.0.0`. GitHub does not allow asset names starting with a dot, so `.env.example` appears as `default.env.example`.

## Inventory and Order: design patterns and SOLID

### Design patterns and techniques

- **Adapter.** `MySqlInventoryRepository`, `PostgreSqlCartRepository` and `PostgreSqlOrderRepository` translate repository operations into SQL and map rows back to domain objects. `HttpCatalogClient`, `HttpInventoryClient` and `HttpPaymentClient` translate client interfaces into HTTP calls.
- **Template Method.** `JsonHandler.handle()` fixes the steps of every Order request and leaves only `route()` to each handler.
- **Data Transfer Objects.** The Inventory request and response records carry JSON at the HTTP boundary and keep it separate from the domain model.
- **Controlled state transitions.** `Reservation` and `Order` change status only through methods that check the current status, so status is never assigned from outside.
- **Immutable value objects.** `StockItem`, `StockRequest`, `CartItem` and `OrderLine` cannot change after construction.
- **Composition root.** `InventoryApplication` is the only place that knows the storage is MySQL. `OrderApplication` is the only place that creates Order's concrete repositories, clients and handlers.
- **Fakes as test doubles.** Inventory and Order tests use small in-memory implementations of the interfaces instead of Mockito. The checkout fakes also act as spies that record their calls.
- **Facade.** `CheckoutService` offers one `checkout()` operation that hides the sequence of Catalog, Inventory, Payment and repository calls.
- **Idempotency key.** The order ID identifies every remote call, so a retry cannot reserve or charge twice.
- **Test-driven development.** Checkout, the HTTP clients, Payment and the handlers were written test first, recorded in separate Red and Green commits.
- **Consumer-driven contracts.** One set of WireMock files describes what Order expects from Inventory. Order's client is tested against the files, and the real Inventory is verified against the same files.
- **Observer.** `CartViewModel` exposes JavaFX properties; the cart and checkout screens bind to them and update when the lines change.
- **Model-View-Controller.** Each JavaFX screen has a View for the controls, a Controller for the actions, and view models such as `CartViewModel` and `OrderViewModel` for displayed data.
- **Strategy.** `OrdersController` receives an `OrderSource` (`history` or `allOrders`), so one controller serves both the customer and the admin order lists.

### SOLID principles

| Principle | How Inventory and Order use it |
| --- | --- |
| Single Responsibility | Models hold rules, services coordinate, repositories handle SQL, handlers translate HTTP. Reading orders (`OrderQueryService`) is separate from editing carts (`CartService`) and from checkout. In the Order API, `IdentityHeaders` reads identity, `ApiError` maps errors and `JsonExchange` handles JSON. In the client, views draw, controllers react, `BackgroundRunner` runs requests and `CheckoutOutcome` explains results. |
| Open/Closed | A new storage backend means a new repository class; the services do not change. |
| Liskov Substitution | The fakes and the SQL repositories honour the same contracts, for example newest-first history and `Optional.empty()` for a missing cart. |
| Interface Segregation | `StockRepository` and `ReservationRepository` are separate. `CartRepository` and `OrderRepository` are separate. In the client, `CartClient`, `OrderClient` and `StockClient` are separate even though `OrderApi` implements two of them. |
| Dependency Inversion | Services receive interfaces through their constructors. Tests pass fakes; the application passes MySQL or PostgreSQL implementations. Client controllers receive API interfaces, and `BookstoreApplication` creates the concrete APIs. |

## Progress overview

| Area | Owner | State |
| --- | --- | --- |
| Inventory model, MySQL, HTTP API | Adam | Done, merged through pull request #1. 8 unit tests, 29 integration tests including the provider contract check. |
| Order cart and order models, repositories, `CartService`, `OrderQueryService`, PostgreSQL persistence | Adam | Done. |
| Checkout: client interfaces, `CheckoutService`, uncertain failures | Adam | Done, test first. Order now has 73 unit tests and 15 integration tests. |
| Catalog models, PostgreSQL, read and admin HTTP API, shared errors | Youness | Done. 86 unit tests, 110 integration tests. |
| Docker images and Compose for Catalog and Inventory | Youness | Done. |
| Gateway Catalog routing, Auth forwarding and admin authorization | Youness | Implemented and tested. |
| Order HTTP API, HTTP clients for Catalog, Inventory and Payment, simulated Payment, Inventory contracts | Adam | Done. Order now has 173 unit tests and 20 integration tests. |
| Gateway routes for cart, orders, admin orders and admin stock | Youness | Done. `/internal/...` stays private. |
| JavaFX cart, checkout, order history, admin stock and orders | Adam | Done. Not yet tried by hand against the running stack. |
| Order and Inventory in Docker Compose, purchase E2E test, Order/Inventory/E2E workflows | Adam | Done. Nine services healthy; the purchase scenario passes locally and in CI. |
| Demo catalogue with covers and stock, admin promote script, client style and usability | Adam | Done. |
| Image publishing, SSH deployment with health check and rollback | Youness | Implemented; skipped while no demo machine is configured. |
| Version-tagged images and GitHub Release with installers | Adam | Done. `v1.0.0` published. |
| UML diagrams, SOLID review, README, catalogue cover grid | Team | Next. |
| Auth models, PBKDF2, registration/login, PostgreSQL, HTTP and refresh/logout | Youness | Implemented and tested: 64 unit cases and 32 integration cases. |
| Gateway/Auth/Catalog E2E | Youness | Six real-service cases passing against isolated PostgreSQL containers. |
| JavaFX login, catalogue, covers, admin books, authors and categories, automatic token renewal | Youness | Done. |
### Gateway: public Catalog routing and Facade role

The API Gateway now forwards public Catalog requests through one entry point.
The planned Facade role will extend to the remaining backend services. JavaFX
will call Gateway instead of keeping separate service addresses.

```text
JavaFX -> Gateway -> Catalog / Auth / Inventory / Order
```

The big idea is to give the client one entrance to BookStore. For book requests,
the implemented backend flow is:

```text
Client -> Gateway -> Catalog -> PostgreSQL
```

| Part | Responsibility |
|---|---|
| `GatewayApplication` | Starts the Gateway and supplies its configuration and dependencies. |
| `GatewayHandler` | Recognizes public Catalog requests, forwards them and returns Catalog's response. |
| Catalog | Keeps responsibility for book searches, business rules and database access. |
| Gateway tests | Check that paths, filters, responses, errors and correlation IDs pass through correctly. |

| Concept | How it applies |
|---|---|
| Facade | Simplifies access to the backend system and hides individual service addresses from the client. |
| API Gateway | Describes the architectural component that routes HTTP requests to the appropriate service. |
| Proxy behavior | Forwards a request to a backend service and returns its response to the caller. |

For example, the client sends `GET /books?title=Java` to Gateway, which forwards
the path, raw query parameters and correlation ID to Catalog. Catalog performs
the search through its service and repository. Gateway returns Catalog's status,
body and supported headers, including `Retry-After`. It generates a shared JSON
503 error if Catalog cannot be reached. It does not access Catalog's database.

The public routes are `GET /books`, `GET /books/{id}`, `GET /authors` and
`GET /categories`. Gateway's own `GET /health` returns 200 without calling
Catalog. Admin and internal routes are unavailable through this version.
Authentication and role checks will be connected when Auth is ready. Gateway
can combine a Facade role with proxy behavior; its name alone does not prove a
design pattern.

The 17 HTTP tests passed with a local Catalog stub, without Docker or PostgreSQL.
They check query forwarding, JSON fields, exact body preservation, upstream
400/404/503 errors, `Retry-After`, connection failures and correlation IDs.
Run `mvn -pl api-gateway -am test`, then start Catalog and run
`GatewayApplication.main()`. Defaults are `CATALOG_URL=http://localhost:8081`
and `GATEWAY_PORT=8080`.

### Gateway files and methods

Gateway receives the client's request, forwards it to Catalog and returns
Catalog's response. Catalog keeps all book and database logic.

#### 1. api-gateway/pom.xml

This file tells Maven what Gateway needs. It contains configuration rather than
Java methods.

| Part | Big idea |
|---|---|
| Parent POM | Inherits shared BookStore configuration, including Java 17. |
| Gson dependency | Converts Gateway-generated error objects into JSON. |
| JUnit dependency | Provides testing tools; test scope keeps them out of production dependencies. |
| Surefire plugin | Runs Gateway tests during `mvn test`. |

Gateway does not need a PostgreSQL driver because Catalog owns database access.

#### 2. GatewayApplication.java

This class prepares and starts Gateway.

| Method | Big idea |
|---|---|
| `main(String[] args)` | Reads Catalog's address and Gateway's port from environment variables, starts Gateway and prints its listening port. |
| `start(URI catalog, int port)` | Creates the HTTP client, Gson, handler and HTTP server. Registers the handler, starts the server and returns it. |

`main()` starts the real application using configuration. Tests call `start()`
with a Catalog stub address and port `0`, which selects an available port.

```java
new GatewayHandler(catalog, client, new Gson());
```

This is constructor dependency injection: the handler receives Catalog's address,
the HTTP client and Gson instead of constructing those dependencies itself.

#### 3. GatewayHandler.java

This class processes incoming HTTP requests and communicates with Catalog.

| Constructor or method | Big idea |
|---|---|
| `GatewayHandler(catalog, client, gson)` | Validates Catalog's address and stores the dependencies needed for forwarding. |
| `handle(HttpExchange exchange)` | Manages the correlation ID, route recognition, method checking, health response, forwarding and closing the exchange. |
| `forward(exchange, id)` | Sends the path and raw query to Catalog, then returns its status, body and supported response headers to the client. |
| `unavailable(exchange, id, exception)` | Logs a failed call to Catalog with its correlation ID and returns `503 SERVICE_UNAVAILABLE`. |
| `sendError(exchange, status, code, message, id)` | Builds and sends a Gateway-generated JSON error. |
| Nested `ErrorResponse` record | Holds `code`, `message` and `correlationId` before Gson converts the error into JSON. |

The handler follows this decision flow:

```text
Request arrives
    -> Preserve or generate correlation ID
    -> Unknown route: 404
    -> Wrong method on a recognized route: 405
    -> GET /health: 200
    -> Otherwise forward to Catalog and return its response
```

For example, `GET /books?authorId=abc` reaches Catalog. Catalog validates the
filter and returns 400; Gateway passes that response back. Gateway does not
duplicate Catalog's input validation or business rules.

#### 4. GatewayHandlerTest.java

This class checks forwarding and failure handling through real HTTP calls to a
controlled Catalog stub. The stub does not connect to PostgreSQL.

```text
Test client -> Real Gateway -> Small Catalog stub
```

| Method | Big idea |
|---|---|
| `startServers()` | Starts the Catalog stub and Gateway before each test invocation, using available ports. |
| `stopServers()` | Stops both servers afterward so tests leave no running servers. |
| `forwardsRoutesQueriesAndCorrelation(path)` | Checks the four read routes, encoded filters, JSON content type and correlation ID. |
| `forwardsTheExactBodyIncludingFormattingAndAccents()` | Checks that Gateway preserves a fixed JSON response, including formatting and accented characters. |
| `preservesCatalogErrorsAndRetryAfter(path, status, code)` | Checks Catalog-generated 400, 404 and 503 responses, including the `Retry-After` header. |
| `rejectsUnsupportedRequests(method, path, status, code)` | Checks unknown routes, unavailable admin/internal routes and unsupported methods. |
| `createsAndForwardsCorrelationWhenNeeded(supplied)` | Checks that a missing or invalid correlation ID becomes a UUID that also reaches Catalog. |
| `generates503WhenCatalogCannotBeReached()` | Stops the stub and checks that Gateway generates its own 503 error. |
| `checksGatewayHealth()` | Checks that Gateway's health endpoint returns 200 with an empty body. |
| `replyAsCatalog(exchange)` | Makes the stub return controlled success and error responses. |
| `request(method, path, id)` | Sends a test request to Gateway and checks the supplied correlation ID in the response header. |
| `assertError(response, status, code)` | Reuses checks for the error status, code, correlation ID and three-field JSON structure. |

Parameterized methods run with several inputs, giving 17 test cases without
17 separate test methods. These are HTTP component/integration tests; their
`*Test` filename makes Surefire run them during `mvn test`. Docker and a database
are not required for these checks.

### Auth foundation: files and methods

These foundation files represent users, define storage contracts and verify
passwords. Registration, login and token services are described in the following
section. Database implementations and HTTP endpoints remain the next steps.

```text
Future registration -> PasswordHasher -> PasswordHash -> UserRepository
Future login -> Read User -> Verify password -> Create session
```

#### 1. Role.java

Defines `CUSTOMER` and `ADMIN`. It has no custom methods. These values describe
account roles; they do not perform permission checks themselves.

#### 2. PasswordHash.java

Stores the algorithm, iteration count, key length, salt and derived hash needed
to verify a password later. Salt and hash bytes are represented as Base64 text.
The original password is not stored in this object.

| Constructor or method | Big idea |
|---|---|
| `PasswordHash(...)` | Rejects unsupported algorithms, invalid parameters, malformed Base64 and inconsistent salt/hash lengths. |
| `toString()` | Returns `PasswordHash[REDACTED]` so printing the object does not reveal its stored values. |

#### 3. User.java

Represents a saved account with an ID, email, password-hash information and role.

| Constructor or method | Big idea |
|---|---|
| `User(...)` | Requires a positive ID, password-hash information and role. Normalizes the email. |
| `normalizeEmail(email)` | Rejects missing/blank email and NUL characters, removes surrounding whitespace and converts to lowercase consistently. |

For example, `  CUSTOMER@Example.com  ` becomes `customer@example.com`.
Complete email-format checks belong to the future registration rules.

#### 4. Session.java

Represents stored session information: token hash, user ID and expiration time.

| Constructor or method | Big idea |
|---|---|
| `Session(...)` | Requires a nonblank token hash, positive user ID and expiration time. |
| `isExpired(now)` | Returns whether the session has reached or passed its expiration time. |

The method receives the current time rather than reading it internally. A
session expiring at 12:00:00 is valid at 11:59:59 and expired at 12:00:00 or later.
Tests can check these boundaries without waiting.

#### 5. SessionResult.java

Represents the future successful login result: raw token, user ID and role.

| Constructor or method | Big idea |
|---|---|
| `SessionResult(...)` | Requires a nonblank token, positive user ID and role. |
| `toString()` | Hides the raw token when the result is printed. |

`Session` stores the token hash and expiration. `SessionResult` carries the raw
token to the authenticated client. Neither model generates tokens.

#### 6. EmailAlreadyUsedException.java

Represents the specific failure that an email already has an account.

| Constructor | Big idea |
|---|---|
| `EmailAlreadyUsedException()` | Creates an exception with the message `Email already registered`. |

The future repository and registration service will use it to distinguish
duplicate emails from other failures.

#### 7. UserRepository.java

Defines user persistence operations without choosing a storage implementation.

| Method | Big idea |
|---|---|
| `findByEmail(normalizedEmail)` | Finds a user by normalized email; returns `null` when absent. |
| `findById(id)` | Finds a user by ID; returns `null` when absent. |
| `add(normalizedEmail, passwordHash, role)` | Saves a new user, generates its ID and returns the saved user. Duplicate emails must be rejected. |

This interface describes a contract; it does not execute SQL or save records.
Future PostgreSQL and in-memory implementations can implement the same contract.

#### 8. TokenRepository.java

Defines session persistence operations.

| Method | Big idea |
|---|---|
| `save(session)` | Stores a session without overwriting an existing token hash. |
| `findByTokenHash(tokenHash)` | Finds its session; returns `null` when unknown. |

The future token service will hash a supplied token before looking it up. This
interface does not generate tokens or check expiration.

#### 9. PasswordHasher.java

Defines the password-hashing contract independently of PBKDF2 implementation
details. The future AuthService can receive this interface through its
constructor, supporting dependency injection and DIP.

| Method | Big idea |
|---|---|
| `hash(password)` | Creates password-hash information for storage. |
| `verify(password, stored)` | Checks an entered password against stored information. |

#### 10. Pbkdf2PasswordHasher.java

Implements PasswordHasher using Java's PBKDF2 cryptographic implementation.
New hashes use `PBKDF2WithHmacSHA256`, 600,000 iterations, a fresh 16-byte random
salt and a 256-bit derived output.

| Method | Big idea |
|---|---|
| `hash(password)` | Validates input, creates a random salt, derives the hash and returns its parameters and Base64 values. |
| `verify(password, stored)` | Uses the stored salt and parameters to derive another hash, then compares the results. |
| `derive(password, salt, algorithm, iterations, keyLength)` | Calls SecretKeyFactory to perform PBKDF2 and clears PBEKeySpec's internal password copy afterward. |
| `requirePassword(password)` | Rejects null or empty password arrays. |

An incorrect password returns false for valid stored information. Missing inputs
are rejected with an exception. Password characters and surrounding spaces are
preserved. Verification reuses the stored salt; it does not generate a new one.

#### 11. AuthModelTest.java

Checks model rules without a database.

| Test method | What it verifies |
|---|---|
| `normalizesEmailAndRedactsSensitiveValuesInToString()` | Email normalization and hiding sensitive values when objects are printed. |
| `rejectsMissingEmail(email)` | Null, empty and blank emails are rejected. |
| `rejectsInvalidUserIds(id)` | User-related objects reject zero and negative user IDs. |
| `checksExpiryBeforeAtAndAfterTheBoundary()` | Expiration works immediately before, at and after the deadline. |
| `rejectsMalformedStoredHashes(value)` | Invalid Base64 or incorrect derived-hash length is rejected. |
| `rejectsInvalidHashParameters(...)` | Unsupported algorithms and invalid iteration/key-length values are rejected. |

Parameterized methods produce 14 test cases from these six methods.

#### 12. Pbkdf2PasswordHasherTest.java

Checks password-hashing behavior.

| Test method | What it verifies |
|---|---|
| `verifiesPasswordsWithoutTrimmingOrChangingCharacters()` | Correct passwords match; removing spaces or entering another password fails. |
| `usesDifferentSaltsForTheSamePassword()` | Two new hashes use different salts, and both verify correctly. |
| `verifiesUsingStoredParameters()` | Verification reads stored parameters instead of assuming current defaults. |
| `rejectsMissingInputs()` | Missing passwords, empty passwords and missing stored information are rejected. |

The low iteration count in the fixed test vector is only for verification tests.
New hashes created by `hash()` use 600,000 iterations. These four tests and the
14 model cases give 18 passing Auth tests.

#### 13. auth-service/pom.xml

| Part | Big idea |
|---|---|
| Parent | Inherits the project's Java and Maven configuration. |
| JUnit dependency | Provides test annotations and assertions. |
| Surefire plugin | Executes tests during `mvn test`. |

The cryptographic APIs are provided by the JDK. No external cryptography library
was added. Run `mvn -pl auth-service -am test` from the repository root.

The four updated package-info.java files only describe their packages. Model
records automatically provide accessors such as `user.email()` and
`stored.salt()`, plus equality methods. Redacted toString methods affect printing
only; future HTTP responses must use appropriate DTOs to avoid exposing stored
password data.

### Auth registration, login and token validation: files and methods

These files separate account registration/login, token management and testing.
They implement Java service operations; PostgreSQL repositories and HTTP
endpoints are not implemented yet.

```text
Registration -> AuthService -> PasswordHasher -> UserRepository
Login -> AuthService -> PasswordHasher -> TokenService -> TokenRepository
Token validation -> TokenService -> Stored session -> Current user
```

#### 1. AuthenticatedUser.java

Represents the identity obtained from a valid token: verified user ID and current
role. It contains no password or raw token. Gateway will later use this identity
to decide whether a protected request is allowed.

| Constructor or method | What it does |
|---|---|
| `AuthenticatedUser(userId, role)` | Rejects a nonpositive user ID or missing role. |
| `userId()` | Generated record accessor returning the verified user ID. |
| `role()` | Generated record accessor returning the verified role. |

#### 2. AuthenticationException.java

Represents failed authentication.

| Constructor | What it does |
|---|---|
| `AuthenticationException(message)` | Creates an exception carrying a public authentication-error message. |

The messages are `Invalid email or password` for refused login and
`Invalid or expired token` for failed token validation. The future HTTP handler
will map this exception to `401 UNAUTHENTICATED`.

#### 3. AuthService.java

Coordinates customer registration and login. Its constructor receives
UserRepository for accounts, PasswordHasher for passwords and TokenService for
login tokens.

| Constructor or method | What it does |
|---|---|
| Constructor | Stores the injected dependencies and rejects missing ones. |
| `register(email, password)` | Validates input, normalizes email, checks duplicates, hashes the password, assigns CUSTOMER, saves the account and returns it with its generated ID. |
| `login(email, password)` | Finds the account, verifies the password, creates a saved token session and returns the raw token, user ID and role. |
| `validatedEmail(email)` | Uses the existing email normalization and checks a basic email format. |
| `requireRegistrationPassword(password)` | Requires 15 to 128 Unicode characters and rejects an entirely blank password without trimming or changing its characters. |

```text
Registration: Validate -> Check duplicate -> Hash -> Save CUSTOMER
Login: Find user -> Verify password -> Save session -> Return login result
```

Registration has no role parameter, so callers cannot select ADMIN. Login uses
the same public message for an unknown email and an incorrect password. Storage
failures propagate instead of being presented as incorrect credentials.
The new registration minimum is not reapplied to existing passwords at login;
login still rejects missing/empty passwords and input above the maximum length.

#### 4. TokenService.java

Creates expiring opaque tokens and resolves valid tokens into verified users.
It receives user/session repositories, a Clock and a positive Duration lifetime.

| Constructor or method | What it does |
|---|---|
| Constructor | Stores dependencies and rejects a zero or negative token lifetime. |
| `issueToken(userId)` | Confirms the user exists, generates 32 random bytes, encodes the raw token, stores its hash and expiration, then returns the raw token. |
| `validateToken(rawToken)` | Checks the 43-character Base64URL format, finds the session by token hash, rejects expiration, finds the associated user and returns verified identity. |
| `hashToken(rawToken)` | Calculates SHA-256 and encodes the result for repository lookup and storage. |
| `invalidToken()` | Creates the standard AuthenticationException used for invalid-token cases. |

The client receives the raw token. The repository stores only its hash, user ID
and expiration. Validation hashes the supplied token again to find its session.
It reads the current role from the user repository rather than trusting client
input. If session storage fails, issueToken throws before returning the token.
Passwords continue to use PBKDF2; the SHA-256 operation here is for random tokens.

#### 5. AuthTestRepositories.java

Replaces PostgreSQL with small collections for service tests. These classes are
test-only implementations, not production storage.

| Class | Storage |
|---|---|
| `Users` | `Map<Long, User>` |
| `Tokens` | `Map<String, Session>` |

| Class and method | What it does |
|---|---|
| `Users.findByEmail(email)` | Searches stored users for the matching email. |
| `Users.findById(id)` | Reads the user from the map using its ID. |
| `Users.add(email, hash, role)` | Normalizes email, rejects duplicates, generates an ID and stores the user. |
| `Tokens.save(session)` | Stores a session under its token hash and rejects an existing hash. |
| `Tokens.findByTokenHash(hash)` | Looks up the stored session. |

The rejectInsert flag simulates duplicate-email rejection during insertion.
The failSave flag simulates session-storage failure. HASH is a known password
hash for existing test accounts; its low iteration count is only test data.
Actual registration uses the production PBKDF2 defaults.

#### 6. AuthServiceTest.java

Checks registration and login independently of PostgreSQL and HTTP.

| Test method | What it proves |
|---|---|
| `registersANormalizedCustomerWithARealPasswordHash()` | Registration generates an ID, normalizes email, stores a verifiable hash and assigns CUSTOMER. |
| `rejectsInvalidEmailWithoutSaving(email)` | Invalid email input creates no account. |
| `rejectsInvalidPasswordWithoutSaving(password)` | Missing, short or blank passwords create no account. |
| `acceptsPasswordLengthBoundaries(length)` | Exactly 15 and 128 characters are accepted. |
| `rejectsTooLongPasswordsAndDuplicateEmailsWithoutChangingUsers()` | Excessive length and duplicate normalized emails are rejected without changing existing accounts. |
| `propagatesDuplicateRejectionDuringInsertion()` | Duplicate rejection from repository insertion reaches the caller. |
| `logsInWithNormalizedEmailAndReturnsTheStoredRole(role)` | Login normalizes email and returns the stored customer/admin identity with a usable token. |
| `rejectsInvalidCredentialsWithoutIssuingTokens(email, password)` | Invalid credentials produce the generic authentication error and no session. |
| `doesNotReturnALoginTokenWhenSessionStorageFails()` | Failed session storage prevents successful login. |

Parameterized inputs produce 24 test cases. The admin-login case seeds an admin
directly into the test repository; it does not use public registration.

#### 7. TokenServiceTest.java

Checks token generation, storage, expiration and identity resolution.

| Method | What it does or proves |
|---|---|
| `serviceAt(now)` | Creates a token service with a fixed clock for deterministic checks. |
| `issuesDifferentRandomTokensAndStoresOnlyTheirHashes()` | Tokens differ, contain 32 decoded bytes and are stored by SHA-256 hash with the expected expiry. |
| `checksExpirationBeforeAtAndAfterTheDeadline(seconds)` | A token works before expiration and fails at or after expiration. |
| `rejectsMissingMalformedAndUnknownTokens(raw)` | Missing, invalid-format and unknown tokens fail authentication. |
| `rejectsTokensWhoseUserWasDeleted()` | A stored session cannot authenticate a user who no longer exists. |
| `returnsTheUsersCurrentRole()` | Validation retrieves the role currently stored on the user. |
| `refusesToIssueTokensForUnknownUsers()` | Unknown users cannot receive a token, and no session is stored. |
| `rejectsNonpositiveLifetimes(seconds)` | Invalid lifetime configuration is rejected. |

These produce 14 test cases without sleeping. Together with the 18 foundation
tests and 24 registration/login cases, Auth now has 56 test cases. Run
`mvn -pl auth-service -am test` from the repository root; no Docker or database
is required for these tests.
