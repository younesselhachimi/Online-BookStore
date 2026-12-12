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

| Line | Code | Why you use it |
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
