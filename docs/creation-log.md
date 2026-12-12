# Catalog creation log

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
