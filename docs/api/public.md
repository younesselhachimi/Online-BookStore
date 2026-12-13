# Bookstore API

| Property | Value |
|---|---|
| Last checked | 2026-12-13 |
| Order and Inventory contract review | Pending |
| Scope | Public routes reached through Gateway |

This document records implemented API behavior. Update it alongside changes to
routes, fields, access rules or outcomes. Route names follow the code rather than
the earlier proposed paths in the team guide.

| Related document | Content |
|---|---|
| [internal.md](internal.md) | Service-to-service endpoints, health checks and the deployment security boundary. |
| [notes.md](notes.md) | Differences from the team guide, known limitations, follow-up tasks and manual PowerShell examples. |
| [auth-flow.md](auth-flow.md) | Login, refresh rotation and logout sequence diagrams. |

Examples use illustrative IDs and token placeholders. Use IDs and actual token
values returned by the application.

## Contents

- [1. General conventions](#1-general-conventions)
- [2. Authentication and access](#2-authentication-and-access)
- [3. Correlation IDs and errors](#3-correlation-ids-and-errors)
- [4. Authentication endpoints](#4-authentication-endpoints)
- [5. Public Catalog endpoints](#5-public-catalog-endpoints)
- [6. Admin Catalog endpoints](#6-admin-catalog-endpoints)
- [7. Cart endpoints](#7-cart-endpoints)
- [8. Order endpoints](#8-order-endpoints)
- [9. Admin Inventory endpoints](#9-admin-inventory-endpoints)
- [10. Implementation references](#10-implementation-references)

## 1. General conventions

The local public base URL is `http://localhost:8080`. JavaFX calls Gateway, which
forwards requests to the owning service.

| Convention | Meaning |
|---|---|
| Format | JSON encoded as UTF-8. |
| Request content type | `Content-Type: application/json` for JSON bodies. Auth and Catalog writes enforce it (415 otherwise); current Order/Inventory parsing is less strict. |
| IDs | Positive Java `long` values, up to 9223372036854775807. |
| Quantities | Java `int` values. Cart/reservation quantities must be positive; stock may be zero. |
| Money | Integer centimes. `12000` means `120.00 MAD`. |
| Birth dates | `YYYY-MM-DD`. |
| Expiration timestamps | ISO-8601 UTC, such as `2026-12-13T12:30:00Z`. |
| Empty lists | List endpoints return 200 with an empty result when no records match. |

### JSON input rules shared by Auth and Catalog writes

| Input | Result |
|---|---|
| Malformed JSON | 400 INVALID_INPUT |
| Unknown field | 400 INVALID_INPUT |
| Repeated (duplicate) field | 400 INVALID_INPUT |
| Incorrectly typed field, such as a numeric string or fraction for an integer | 400 INVALID_INPUT |
| NUL character in a text field | 400 INVALID_INPUT |
| Missing or unsupported `Content-Type` | 415 UNSUPPORTED_MEDIA_TYPE |

### Gateway request handling order

| Step | Check | Failure |
|---|---|---|
| 1 | Path is a supported public route. | 404 ROUTE_NOT_FOUND |
| 2 | Method is supported on that path. | 405 METHOD_NOT_ALLOWED with an `Allow` header |
| 3 | Protected routes: access token is valid (verified through Auth). | 401 UNAUTHENTICATED, or 503 if Auth is unavailable |
| 4 | ADMIN routes: verified role is ADMIN. | 403 FORBIDDEN |
| 5 | Stock, cart-item and order-detail paths: ID is a decimal positive `long` without a leading plus or leading zeros. | 400 INVALID_INPUT |
| 6 | Forward to the owning service and return its status, body and relevant headers. | 503 SERVICE_UNAVAILABLE if the service is unreachable |

### Public route summary

Access and common Gateway errors are defined in sections 2 and 3. "Main errors"
highlights endpoint-specific cases rather than repeating every authentication,
method, service-unavailability or unexpected-server error. Refresh and logout use
a refresh token in the body, not Bearer authentication.

| Method | Path | Access | Service | Success | Main errors |
|---|---|---|---|---|---|
| GET | `/health` | Public | Gateway | 200 | No downstream dependency check. |
| POST | `/auth/register` | Public | Auth | 201 | 400 INVALID_INPUT; 409 CONFLICT; 415. |
| POST | `/auth/login` | Public | Auth | 200 | 400 INVALID_INPUT; 401 UNAUTHENTICATED; 415. |
| POST | `/auth/refresh` | Refresh token | Auth | 200 | 400 INVALID_INPUT; 401 UNAUTHENTICATED; 415. |
| POST | `/auth/logout` | Refresh token | Auth | 204 | 400 INVALID_INPUT; 401 for invalid token format; 415. |
| GET | `/books` | Public | Catalog | 200 | 400 INVALID_INPUT for invalid/repeated/unknown filters. |
| GET | `/books/{id}` | Public | Catalog | 200 | 400 INVALID_INPUT; 404 BOOK_NOT_FOUND. |
| GET | `/authors` | Public | Catalog | 200 | Common service/server failures. |
| GET | `/categories` | Public | Catalog | 200 | Common service/server failures. |
| POST | `/admin/books` | ADMIN | Catalog | 201 | 400 INVALID_INPUT, including unknown author/category; 415. |
| PUT | `/admin/books/{id}` | ADMIN | Catalog | 200 | 400 INVALID_INPUT; 404 BOOK_NOT_FOUND; 415. |
| POST | `/admin/authors` | ADMIN | Catalog | 201 created; 200 reused/candidates | 400 INVALID_INPUT; 415. |
| POST | `/admin/categories` | ADMIN | Catalog | 201 | 400 INVALID_INPUT; 409 CONFLICT; 415. |
| GET | `/cart` | Authenticated | Order | 200 | Common authentication/service/server failures. |
| POST | `/cart/items` | Authenticated | Order | 200 | 400 INVALID_INPUT; 404 BOOK_NOT_FOUND. |
| PUT | `/cart/items/{bookId}` | Authenticated | Order | 200 | 400 INVALID_INPUT, including absent cart item. |
| DELETE | `/cart/items/{bookId}` | Authenticated | Order | 200 | 400 INVALID_INPUT, including absent cart item. |
| POST | `/orders` | Authenticated | Order | 201 / 202 | 409 EMPTY_CART or CHECKOUT_IN_PROGRESS; 404 BOOK_NOT_FOUND. Inspect the returned order status too. |
| GET | `/orders` | Authenticated | Order | 200 | Common authentication/service/server failures. |
| GET | `/orders/{id}` | Authenticated | Order | 200 | 400 INVALID_INPUT; 404 ORDER_NOT_FOUND. |
| GET | `/admin/orders` | ADMIN | Order | 200 | Common ADMIN/service/server failures. |
| GET | `/admin/stock/{bookId}` | ADMIN | Inventory | 200 | 400 INVALID_INPUT; 404 STOCK_NOT_FOUND. |
| PUT | `/admin/stock/{bookId}` | ADMIN | Inventory | 200 | 400 INVALID_INPUT. Missing stock is created. |

## 2. Authentication and access

Protected requests require exactly one Authorization header:

```http
Authorization: Bearer <access-token>
```

| Access | Allowed callers |
|---|---|
| Public | Anyone. |
| Authenticated | A valid CUSTOMER or ADMIN session. |
| ADMIN | A valid ADMIN session. |

### Common Gateway failures for protected requests

| Status/code | Applies to | Meaning |
|---|---|---|
| 401 UNAUTHENTICATED | Every Bearer-protected route. | Token missing, malformed, invalid, expired or rejected. |
| 403 FORBIDDEN | ADMIN-required routes. | Auth verified a CUSTOMER rather than an ADMIN. |
| 503 SERVICE_UNAVAILABLE | Every Bearer-protected route. | Auth is unavailable or its verification response cannot be trusted. |

The route/method and downstream-failure rules from section 3 also apply. Endpoint
error tables below add domain-specific errors to these common failures.

### Access rules

| Rule | Behavior |
|---|---|
| Cart and customer-order routes | Gateway does not require the CUSTOMER role specifically, so an ADMIN is not rejected with 403. Such operations use that admin's own user ID. |
| Individual order reads | Order enforces ownership, with an admin exception (section 8). |
| Caller-supplied identity headers | Gateway never copies caller-supplied `X-User-Id`, `X-User-Role` or `Authorization` headers to business services. |
| Verified identity | For authenticated routes, Gateway sets the identity verified by Auth (example below). |
| Registration role | Public registration always assigns CUSTOMER. ADMIN accounts require controlled provisioning; clients cannot select their role. |

Verified identity forwarded by Gateway:

```http
X-User-Id: 7
X-User-Role: CUSTOMER
```

## 3. Correlation IDs and errors

Clients may send:

```http
X-Correlation-Id: request-123
```

| Supplied value | Gateway behavior |
|---|---|
| 1 to 128 letters, digits, dots, underscores or hyphens | Preserved. |
| Missing or any other value | Replaced by a generated UUID. |
| In all cases | Forwarded to the destination service and returned in the response header. |

Typical error body:

```json
{
  "code": "BOOK_NOT_FOUND",
  "message": "Book not found",
  "correlationId": "request-123"
}
```

Clients should inspect the HTTP status and `code`. Message wording is not a
stable machine-readable contract. A `404 ROUTE_NOT_FOUND` is different from a
missing book or stock record.

Gateway-generated 401 responses also include:

```http
WWW-Authenticate: Bearer
```

This header is not promised for every service's direct 401 response. Gateway
preserves relevant downstream headers when forwarding a service response.

| Status | Meaning |
|---|---|
| 400 | Invalid fields, identifiers or parsed request input. |
| 401 | Authentication missing, invalid or expired. |
| 403 | Caller lacks permission. |
| 404 | Unknown route or missing/inaccessible resource. |
| 405 | Unsupported method; Gateway includes `Allow`. |
| 409 | Duplicate or conflicting operation. |
| 415 | Unsupported content type where enforced. |
| 500 | Unexpected application failure. |
| 503 | Service or database unavailable. |

Health responses and checkout outcome objects are exceptions to the usual error
body shape. They are documented in their own sections.

## 4. Authentication endpoints

| Method | Path | Access | Success |
|---|---|---|---|
| POST | `/auth/register` | Public | 201 with userId. |
| POST | `/auth/login` | Public | 200 with tokens and identity. |
| POST | `/auth/refresh` | Refresh token in the body; no access token required. | 200 with renewed tokens and identity. |
| POST | `/auth/logout` | Refresh token in the body; no access token required. | 204, empty body. |

### Register

**Method and path:** `POST /auth/register`  
**Access:** Public.

**Request fields**

`email` and `password` are required. The server assigns CUSTOMER.

| Field / rule | Behavior |
|---|---|
| `email` | Required. Normalized consistently, including surrounding whitespace and case. |
| `password` | Required. 15 to 128 Unicode code points; cannot consist entirely of whitespace. Not trimmed or lowercased. |
| Other fields | Only email and password are accepted; the shared JSON input rules apply. |
| Session | Registration does not log the user in automatically. |
| Secrets | Password hashes, salts and hashing parameters are never public response fields. |

**Request example**

```http
POST /auth/register
```

```json
{
  "email": "customer@example.com",
  "password": "a long bookstore password"
}
```

**Success response: 201 Created**

Response: 201.

```json
{"userId": 7}
```


**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid registration fields or JSON. |
| 409 CONFLICT | Normalized email already exists. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Database unavailable. |

### Login

**Method and path:** `POST /auth/login`  
**Access:** Public.

**Request fields**

`email` and `password` are required; use the registration credential shape.

**Request example**

```http
POST /auth/login
```

```json
{"email":"customer@example.com","password":"a long bookstore password"}
```

**Success response: 200 OK**

Response: 200.

```json
{
  "token": "<access-token>",
  "userId": 7,
  "role": "CUSTOMER",
  "refreshToken": "<refresh-token>",
  "expiresAt": "2026-12-13T12:30:00Z",
  "refreshExpiresAt": "2026-12-20T12:00:00Z"
}
```

| Property | Value |
|---|---|
| Access token lifetime | 30 minutes by default, capped at the refresh-session deadline. |
| Refresh session lifetime | Seven days from login by default. |
| Token format | 43-character URL-safe opaque values, not JWTs. Auth stores only token hashes. |
| Authoritative times | `expiresAt` and `refreshExpiresAt` in the response. |
| Caching | Auth responses include `Cache-Control: no-store`. |
| Failed login | Unknown email and incorrect password return the same 401 UNAUTHENTICATED. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Malformed JSON or missing/incorrectly typed credential fields. |
| 401 UNAUTHENTICATED | Unknown email or incorrect credentials. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Auth or its database is unavailable. |

### Refresh

**Method and path:** `POST /auth/refresh`  
**Access:** Refresh token in the JSON body; no Bearer token required.

**Request fields**

`refreshToken` is required.

**Request example**

```http
POST /auth/refresh
```

See the [authentication flow diagrams](auth-flow.md#refresh-support-and-client-automation)
for the rotation/replay sequence. The wire contract is specified here.

```json
{"refreshToken": "<current-refresh-token>"}
```

**Success response: 200 OK**

Response: 200 with the same fields as login, including newly issued access and
refresh tokens. The original refresh-session expiration is preserved.

| Rule | Client consequence |
|---|---|
| Both tokens are replaced. | Store the new access and refresh tokens together. |
| A refresh token is consumed on successful rotation. | Never send it again. |
| Reusing a consumed refresh token revokes the session family. | The user must sign in again. |
| An expired, revoked or rejected refresh token returns 401 UNAUTHENTICATED. | Clear the session and show sign-in. |
| A session is expired at its deadline, not only after it. | Treat the deadline itself as expired. |
| A lost response may mean Auth already consumed the token. | Coordinate simultaneous refreshes; do not blindly resend the old token. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Malformed JSON or missing/incorrectly typed refreshToken. |
| 401 UNAUTHENTICATED | Malformed, unknown, expired, revoked or consumed refresh token. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Auth or its database is unavailable; an uncertain rotation must not be blindly retried. |

### Logout

**Method and path:** `POST /auth/logout`  
**Access:** Refresh token in the JSON body; no Bearer token required.

**Request fields**

`refreshToken` is required.

**Request example**

```http
POST /auth/logout
```

```json
{"refreshToken": "<refresh-token>"}
```

**Success response: 204 No Content**

Response: 204 No Content.

| Case | Result |
|---|---|
| Valid refresh token | Auth revokes its session family, invalidating its access tokens. |
| Correctly formatted but unknown or already-revoked token | Can also return 204. |
| Invalid token format | 401. |
| Invalid JSON request shape | 400. |
| Access token | Not required. |
| Account | Logout does not delete the registered account. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Malformed JSON or missing/incorrectly typed refreshToken. |
| 401 UNAUTHENTICATED | Invalid refresh-token format; a correctly formatted unknown token can return 204. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Auth or its database is unavailable; server revocation is not confirmed. |

## 5. Public Catalog endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/books` | List or search books. |
| GET | `/books/{id}` | Read one book. |
| GET | `/authors` | List author choices. |
| GET | `/categories` | List category choices. |

Books and authors are identified by ID. Equal display names or book titles do not
make records interchangeable.

### List/search books

**Method and path:** `GET /books`  
**Access:** Public.

**Request fields**

Optional query filters: `title`, `authorId`, `categoryId`. No request body.

**Request example**

```http
GET /books
```

Examples:

```text
GET /books
GET /books?title=clean%20code
GET /books?authorId=1&categoryId=2
GET /books?title=java&authorId=1&categoryId=2
```

| Filter | Behavior |
|---|---|
| `title` | Optional case-insensitive title search. A blank title behaves like an omitted title. |
| `authorId` | Optional positive author ID. |
| `categoryId` | Optional positive category ID. |
| Combination | All supplied filters apply together; omitted filters do not restrict results. |
| No matches | 200 with `[]`. |
| Rejected | Unknown/repeated query parameters, invalid numeric filters, overflowing IDs and NUL characters return 400. |

**Success response: 200 OK**

The list returns a JSON array:

```json
[
{
  "id": 27,
  "title": "Clean Code",
  "authorId": 1,
  "authorName": "Robert C. Martin",
  "categoryId": 2,
  "categoryName": "Programming",
  "priceInCentimes": 12000,
  "coverReference": null
}
]
```

`coverReference` is metadata; the API does not provide a public image-serving
`/covers/...` route.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid, overflowing, unknown or repeated filter, or a NUL character. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. |

### Read one book

**Method and path:** `GET /books/{id}`  
**Access:** Public.

**Request fields**

Path `id`: positive book ID. No request body.

**Request example**

```http
GET /books/27
```

**Success response: 200 OK**

`GET /books/27` returns one book object using the fields shown in [List/search books](#listsearch-books), without the surrounding array. `/books/` and paths containing
an extra segment are unsupported routes.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid/nonpositive/overflowing ID. |
| 404 BOOK_NOT_FOUND | No book with the requested ID. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. |

### List authors

**Method and path:** `GET /authors`  
**Access:** Public.

**Request fields**

None. No request body.

**Request example**

```http
GET /authors
```

**Success response: 200 OK**

`GET /authors` returns 200 with an array. `birthDate` and `nationality` may be
null. An empty list is `[]`.

```json
[
  {
    "id": 1,
    "name": "Robert C. Martin",
    "birthDate": "1952-12-05",
    "nationality": "American"
  }
]
```

**Errors**

| Status/code | Meaning |
|---|---|
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable; an empty table is instead 200 with []. |

### List categories

**Method and path:** `GET /categories`  
**Access:** Public.

**Request fields**

None. No request body.

**Request example**

```http
GET /categories
```

**Success response: 200 OK**

`GET /categories` returns 200:

```json
[{"id": 2, "name": "Programming"}]
```

**Errors**

| Status/code | Meaning |
|---|---|
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable; an empty table is instead 200 with []. |

## 6. Admin Catalog endpoints

| Method | Path | Access | Success |
|---|---|---|---|
| POST | `/admin/books` | ADMIN | 201 with the saved book. |
| PUT | `/admin/books/{id}` | ADMIN | 200 with the updated book. |
| POST | `/admin/authors` | ADMIN | 201 created, or 200 reused/candidates. |
| POST | `/admin/categories` | ADMIN | 201 with generated ID and name. |

All these operations require an admin access token and a JSON content type.
Gateway returns 401 for failed authentication and 403 for a verified non-admin.
Catalog additionally checks the trusted admin role header. The shared JSON input
rules from section 1 apply.

### Create a book

**Method and path:** `POST /admin/books`  
**Access:** ADMIN.

**Request fields**

Required: `title`, `authorId`, `categoryId`, `priceInCentimes`. Optional: `coverReference`. Omit `id`.

| Field | Required | Rule |
|---|---|---|
| `id` | No — must be omitted | Catalog generates the ID. |
| `title` | Yes | Cannot be blank or contain NUL. |
| `authorId` | Yes | Must reference an existing Catalog author; otherwise 400. |
| `categoryId` | Yes | Must reference an existing Catalog category; otherwise 400. |
| `priceInCentimes` | Yes | Nonnegative integer within the Java `long` range. Numeric strings, fractions and other numeric syntax are rejected. |
| `coverReference` | No (nullable) | Cannot contain NUL. |

**Request example**

```http
POST /admin/books
```

```json
{
  "title": "Clean Code",
  "authorId": 1,
  "categoryId": 2,
  "priceInCentimes": 12000,
  "coverReference": null
}
```

**Success response: 201 Created**

Response: 201 with the book response shape (section 5) and `Location: /books/27`.

Creating a book does not create an Inventory stock record (see section 9).

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid body or unknown author/category ID. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. |

### Edit a book

**Method and path:** `PUT /admin/books/{id}`  
**Access:** ADMIN.

**Request fields**

Path `id` and the same JSON fields as creation. This is a full update.

**Request example**

```http
PUT /admin/books/27
```

```json
{"title":"Clean Code","authorId":1,"categoryId":2,"priceInCentimes":12000,"coverReference":null}
```

**Success response: 200 OK**

Returns the updated book using the [book response shape](#listsearch-books), with the same ID.

`PUT /admin/books/27` accepts the same fields as creation.

| Property | Behavior |
|---|---|
| Update type | Full update, not a partial PATCH. |
| Clearing a cover | Send `"coverReference": null`. |
| Response | 200 with the same book ID. |
| Missing book | 404 BOOK_NOT_FOUND when the remaining fields and referenced records are valid. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid ID/body or unknown author/category ID. |
| 404 BOOK_NOT_FOUND | Book missing, with otherwise valid fields/references. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. |

### Create or resolve an author

**Method and path:** `POST /admin/authors`  
**Access:** ADMIN.

**Request fields**

Required: `name`. Optional: `birthDate`, `nationality`, `differentPerson`.

| Field | Required | Rule |
|---|---|---|
| `name` | Yes | Whitespace is normalized. |
| `birthDate` | No (nullable) | Valid date, not in the future. |
| `nationality` | No (nullable) | Free text. |
| `differentPerson` | No | Defaults to false when omitted; if present, must be a boolean (not null or a string). |

**Request example**

```http
POST /admin/authors
```

```json
{
  "name": "Ahmed Hassan",
  "birthDate": null,
  "nationality": null,
  "differentPerson": false
}
```

**Success response: 201 Created or 200 OK**

Exactly one outcome is returned:

| Situation | Status | Response content |
|---|---|---|
| New name | 201 | `createdAuthor` set. |
| Exactly one record with matching details and no books | 200 | `reusedAuthor` set. |
| Multiple eligible reusable records | 200 | `matches` lists the candidates. |
| Same-name records but none reusable (first attempt) | 200 | `matches` lists the candidates. To confirm a different person, repeat with `differentPerson: true`. |
| Confirmation with `differentPerson: true` | 201 or 200 | Rechecks the same rules: it does not force creation and can still return a reused author or candidates. |

To use a candidate, send its ID in the book request; there is no separate
selection endpoint.

Response examples, one per outcome:

```json
{"createdAuthor":{"id":12,"name":"Ahmed Hassan","birthDate":null,"nationality":null},"reusedAuthor":null,"matches":[]}
```

```json
{"createdAuthor":null,"reusedAuthor":{"id":12,"name":"Ahmed Hassan","birthDate":null,"nationality":null},"matches":[]}
```

```json
{
  "createdAuthor": null,
  "reusedAuthor": null,
  "matches": [
    {"id":12,"name":"Ahmed Hassan","birthDate":null,"nationality":null},
    {"id":27,"name":"Ahmed Hassan","birthDate":null,"nationality":null}
  ]
}
```

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid name/date/nationality/confirmation or malformed, unknown or repeated fields. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. Same-name candidates are a 200 outcome, not an error. |

### Create a category

**Method and path:** `POST /admin/categories`  
**Access:** ADMIN.

**Request fields**

`name` is required.

**Request example**

```http
POST /admin/categories
```

```json
{"name": "Programming"}
```

**Success response: 201 Created**

Response: 201.

```json
{"id": 2, "name": "Programming"}
```

| Rule | Behavior |
|---|---|
| Blank or invalid name | 400. |
| Duplicate name (ignoring case and surrounding spaces) | 409 CONFLICT. PostgreSQL enforces uniqueness during insertion. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Blank/invalid name or invalid JSON fields. |
| 409 CONFLICT | Name already exists ignoring case and surrounding spaces. |
| 415 UNSUPPORTED_MEDIA_TYPE | JSON content type missing/unsupported. |
| 503 SERVICE_UNAVAILABLE | Catalog or its database is unavailable. |

## 7. Cart endpoints

All cart endpoints require authentication and operate on the verified user's
cart. CUSTOMER and ADMIN are currently accepted. The client cannot supply a
different customer ID.

| Method | Path | Behavior |
|---|---|---|
| GET | `/cart` | Read the current user's cart. |
| POST | `/cart/items` | Add quantity to an existing/new cart item. |
| PUT | `/cart/items/{bookId}` | Set absolute quantity. |
| DELETE | `/cart/items/{bookId}` | Remove the item. |

### Read cart

**Method and path:** `GET /cart`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

None. The verified identity selects the cart. No request body.

**Request example**

```http
GET /cart
```

**Success response: 200 OK**

`GET /cart` returns 200:

```json
{"customerId":7,"items":[{"bookId":27,"quantity":2}]}
```

An empty cart is an object with an empty items list, not a bare array:

```json
{"customerId":7,"items":[]}
```

Cart responses contain book IDs and quantities. The client obtains book names and
display prices from Catalog; those prices are estimates until checkout.

**Errors**

| Status/code | Meaning |
|---|---|
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable; an empty cart is a 200 object with items: []. |

### Add an item

**Method and path:** `POST /cart/items`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

`bookId` and `quantity` are required positive integers.

**Request example**

```http
POST /cart/items
```

```json
{"bookId":27,"quantity":2}
```

**Success response: 200 OK**

Response: 200 with the updated cart.

| Property | Behavior |
|---|---|
| Effect | Adds to the existing quantity: 3 in the cart + 2 added = 5. |
| Idempotency | Not idempotent; repeating the request adds again. |
| `bookId`, `quantity` | Both required and positive; otherwise 400. |
| Book absent from Catalog | 404 BOOK_NOT_FOUND. |
| Catalog unavailable | Can return 503. |
| Stock | Adding to a cart does not reserve stock. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Missing/invalid bookId or quantity, or unreadable body. |
| 404 BOOK_NOT_FOUND | Catalog does not contain the requested book. |
| 503 SERVICE_UNAVAILABLE | Order, Catalog or a required database is unavailable. |

### Set quantity

**Method and path:** `PUT /cart/items/{bookId}`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

Path `bookId`; required positive JSON `quantity`.

**Request example**

```http
PUT /cart/items/27
```

```json
{"quantity":4}
```

**Success response: 200 OK**

Response: 200 with absolute quantity 4 in the updated cart.

| Property | Behavior |
|---|---|
| Effect | Sets the absolute quantity; it does not add. |
| `quantity` | Must be positive. Use DELETE rather than zero to remove an item. |
| Item absent from the cart | 400 INVALID_INPUT. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid path ID/quantity/body or item is absent from the cart. |
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable. |

### Remove item

**Method and path:** `DELETE /cart/items/{bookId}`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

Path `bookId`. No request body.

**Request example**

```http
DELETE /cart/items/27
```

**Success response: 200 OK**

`DELETE /cart/items/27` requires no body and returns 200 with the updated cart.
Current behavior returns 400 INVALID_INPUT when the item is already absent, so a
repeated deletion is not silently accepted.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid path ID or item is already absent from the cart. |
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable. |

## 8. Order endpoints

| Method | Path | Access |
|---|---|---|
| POST | `/orders` | Authenticated checkout. |
| GET | `/orders` | Authenticated user's history. |
| GET | `/orders/{id}` | Authenticated; Order checks ownership. |
| GET | `/admin/orders` | ADMIN, all orders. |

### Order response shape

```json
{
  "id": 101,
  "customerId": 7,
  "status": "CONFIRMED",
  "totalInCentimes": 24000,
  "paymentReference": "PAY-101",
  "lines": [
    {"bookId":27,"title":"Clean Code","unitPriceInCentimes":12000,"quantity":2}
  ]
}
```

| Field | Meaning |
|---|---|
| `id` | Order ID allocated by Order. |
| `customerId` | Verified user who placed the order. |
| `status` | PENDING, RESERVED, CONFIRMED, FAILED or OUTCOME_UNKNOWN. |
| `totalInCentimes` | Authoritative total recorded at checkout. |
| `paymentReference` | Simulator reference; may be omitted when null. |
| `failureReason` | Present on failed or uncertain orders; may be omitted when null. |
| `lines` | Snapshot of title, unit price and quantity at checkout. Order responses use `lines`, not `items`. |

### Checkout

**Method and path:** `POST /orders`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

None. Uses the verified user's saved cart. No request body.

**Request example**

```http
POST /orders
```

`POST /orders` requires no request body.

**Success response: 201 Created or 202 Accepted**

| Step | Order service action |
|---|---|
| 1 | Read the authenticated user's saved cart. |
| 2 | Obtain live Catalog details and prices; allocate an order ID. |
| 3 | Reserve the items in Inventory. |
| 4 | Request simulated payment. |
| 5 | Approval: confirm the stock. Refusal: attempt to release the stock. |
| 6 | Record the resulting order state and return it. |

| Result | HTTP response |
|---|---|
| Recorded CONFIRMED order | 201 with order object. |
| Recorded FAILED order, including shortage or payment refusal | 201 with order object and `failureReason`. |
| Recorded OUTCOME_UNKNOWN order | 202 with order object. |
| Empty cart | 409 EMPTY_CART. |
| An unresolved checkout exists | 409 CHECKOUT_IN_PROGRESS. |
| Catalog book missing | 404 BOOK_NOT_FOUND. |
| Dependency fails before an order outcome can be returned | Typically 503 SERVICE_UNAVAILABLE. |

| Client rule | Reason |
|---|---|
| Inspect `status`; a 201 alone does not mean payment succeeded. | FAILED orders also return 201. |
| Use the `Location: /orders/{id}` header or the order ID. | Every order response includes it. |
| Never automatically repeat checkout after a timeout or uncertain result. | The first attempt may have been recorded; read order history instead. |
| Expect the cart to be cleared only after success. | Failed or uncertain checkout retains the cart. |
| Check `failureReason` after a failed release. | A failed release can leave stock held; the reason can indicate that release is pending. |

**Errors**

| Status/code | Meaning |
|---|---|
| 409 EMPTY_CART | The authenticated user has no items to purchase. |
| 409 CHECKOUT_IN_PROGRESS | A previous order remains unresolved. |
| 404 BOOK_NOT_FOUND | A cart book no longer exists in Catalog. |
| 503 SERVICE_UNAVAILABLE | Order/dependency unavailable before an order outcome can be returned, or Gateway cannot reach Order. |

### History

**Method and path:** `GET /orders`  
**Access:** Authenticated (CUSTOMER or ADMIN).

**Request fields**

None. No request body.

**Request example**

```http
GET /orders
```

**Success response: 200 OK**

`GET /orders` returns 200 with an array of the current user's order objects.
Empty history returns `[]`.

**Errors**

| Status/code | Meaning |
|---|---|
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable; no history is 200 with []. |

### One order

**Method and path:** `GET /orders/{id}`  
**Access:** Authenticated; owner or ADMIN.

**Request fields**

Path `id`: positive order ID. No request body.

**Request example**

```http
GET /orders/101
```

**Success response: 200 OK**

`GET /orders/101` returns one order object.

| Caller | Can read |
|---|---|
| ADMIN | Any order. |
| Other users | Only their own orders. A missing or someone else's order returns 404 ORDER_NOT_FOUND. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid/nonpositive/overflowing path ID. |
| 404 ORDER_NOT_FOUND | Order absent or hidden from a non-owner. |
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable. |

### All orders

**Method and path:** `GET /admin/orders`  
**Access:** ADMIN.

**Request fields**

None. No request body.

**Request example**

```http
GET /admin/orders
```

**Success response: 200 OK**

`GET /admin/orders` returns 200 with all order objects, including customer IDs,
totals and statuses. A CUSTOMER token returns 403.

**Errors**

| Status/code | Meaning |
|---|---|
| 403 FORBIDDEN | Verified caller is not ADMIN. |
| 503 SERVICE_UNAVAILABLE | Order or its database is unavailable. |

## 9. Admin Inventory endpoints

| Method | Path | Access | Success |
|---|---|---|---|
| GET | `/admin/stock/{bookId}` | ADMIN | 200 with stock levels. |
| PUT | `/admin/stock/{bookId}` | ADMIN | 200 with saved stock levels. |

### Stock response shape

```json
{"bookId":27,"onHand":10,"available":7}
```

| Quantity | Meaning |
|---|---|
| `onHand` | Copies currently held in stock. |
| `available` | Copies that another reservation can still take. |
| held (calculated) | `onHand - available`: copies reserved by open orders. Not a response field. |

### Read stock

**Method and path:** `GET /admin/stock/{bookId}`  
**Access:** ADMIN.

**Request fields**

Path `bookId`: positive Catalog book ID. No request body.

**Request example**

```http
GET /admin/stock/27
```

**Success response: 200 OK**

`GET /admin/stock/27` returns 200 with the shape above. A missing stock record
returns 404 STOCK_NOT_FOUND; this does not establish that the Catalog book is
missing.

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid/nonpositive/overflowing path ID. |
| 404 STOCK_NOT_FOUND | No Inventory stock record exists for this book ID. |
| 503 SERVICE_UNAVAILABLE | Inventory or its database is unavailable. |

### Set stock

**Method and path:** `PUT /admin/stock/{bookId}`  
**Access:** ADMIN.

**Request fields**

Path `bookId`; required nonnegative JSON `onHand`.

**Request example**

```http
PUT /admin/stock/27
```

```json
{"onHand":15}
```

**Success response: 200 OK**

Response: 200 with the stock response shape.

| Rule | Behavior |
|---|---|
| Meaning of `onHand` | Sets an absolute quantity; it does not add copies. |
| Zero | Allowed. |
| Negative value | 400 INVALID_INPUT. |
| Value below held copies | 400 INVALID_INPUT; stock is not changed. |
| No stock record yet | The first update creates it with zero held copies (not STOCK_NOT_FOUND). |
| Book ID check | Inventory stores book IDs independently and does not verify them against Catalog. Clients should select IDs returned by Catalog. |
| Book and stock creation | Separate writes in separate databases. If stock creation fails after a book is saved, check the outcome and retry the stock operation; do not create the book again. |

**Errors**

| Status/code | Meaning |
|---|---|
| 400 INVALID_INPUT | Invalid ID/body, missing onHand, negative quantity or quantity below held copies. |
| 503 SERVICE_UNAVAILABLE | Inventory or its database is unavailable. |

## 10. Implementation references

| Topic | Source |
|---|---|
| Gateway routing, identity and correlation | [GatewayHandler.java](../../api-gateway/src/main/java/com/bookstore/gateway/routing/GatewayHandler.java) |
| Auth HTTP requests and responses | [AuthHandler.java](../../auth-service/src/main/java/com/bookstore/auth/api/AuthHandler.java) |
| Auth token lifetimes and rotation | [TokenService.java](../../auth-service/src/main/java/com/bookstore/auth/service/TokenService.java) |
| Catalog search and reads | [CatalogHandler.java](../../catalog-service/src/main/java/com/bookstore/catalog/api/CatalogHandler.java) |
| Admin book writes | [AdminBookHandler.java](../../catalog-service/src/main/java/com/bookstore/catalog/api/AdminBookHandler.java) |
| Author and category writes | [AdminLookupHandler.java](../../catalog-service/src/main/java/com/bookstore/catalog/api/AdminLookupHandler.java) |
| Cart routes | [CartHandler.java](../../order-service/src/main/java/com/bookstore/order/api/CartHandler.java) |
| Order routes and response statuses | [OrderHandler.java](../../order-service/src/main/java/com/bookstore/order/api/OrderHandler.java) |
| Checkout outcomes | [CheckoutService.java](../../order-service/src/main/java/com/bookstore/order/service/CheckoutService.java) |
| Inventory routes and errors | [InventoryHandler.java](../../inventory-service/src/main/java/com/bookstore/inventory/api/InventoryHandler.java) |
