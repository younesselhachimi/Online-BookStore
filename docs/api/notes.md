# Bookstore API notes

| Property | Value |
|---|---|
| Last checked | 2026-12-13 |
| Order and Inventory contract review | Pending |
| Contract | [api.md](api.md) (public), [api-internal.md](api-internal.md) (internal) |

This file collects what is not part of the contract itself: how the implemented
API differs from the team guide, known limitations, follow-up tasks and manual
test commands. Suggested changes here are not promises of implemented behavior.

## Contents

- [1. Differences from the team guide and shared contract](#1-differences-from-the-team-guide-and-shared-contract)
- [2. Known limitations](#2-known-limitations)
- [3. Remaining verification and alignment tasks](#3-remaining-verification-and-alignment-tasks)
- [4. Manual examples (PowerShell)](#4-manual-examples-powershell)

## 1. Differences from the team guide and shared contract

The [team guide](<Online_Bookstore_Team_Implementation_Guide (1).pdf>) contains
proposed API shapes. This table records the implemented differences together; it
does not imply that every contract difference has been reviewed or approved.

| Topic | Guide proposal / shared goal | Current implementation |
|---|---|---|
| Add to cart | POST `/cart/items/{bookId}/increment` adds one copy. | POST `/cart/items` accepts bookId and quantity and adds that quantity. |
| Checkout path | POST `/orders/checkout`. | POST `/orders`. |
| History path | GET `/orders/history`. | GET `/orders`. |
| Checkout success status | 200 with a confirmed order or a documented error. | 201 with CONFIRMED or FAILED; 202 with OUTCOME_UNKNOWN. Clients inspect order status. |
| Empty cart | 400 EMPTY_CART. | 409 EMPTY_CART. |
| Unknown checkout outcome | Shared error meaning 503 CHECKOUT_OUTCOME_UNKNOWN. | Recorded OUTCOME_UNKNOWN order returned with 202 and its order ID. |
| Recorded payment refusal/shortage | Shared error codes include PAYMENT_REFUSED / OUT_OF_STOCK. | Checkout returns a FAILED order with failureReason and 201; Inventory reserve itself returns 409 OUT_OF_STOCK. |
| Order purchase lines | `items` on OrderDto. | `lines` on OrderResponse. Cart/reservation requests still use items. |
| Empty cart response | The guide describes an empty cart as an empty array. | A CartResponse object with customerId and items: []. |
| Repeated cart deletion | The guide describes safe repeated deletion. | Removing an already absent item returns 400 INVALID_INPUT. |
| Admin book creation input | Proposed input includes id. | Request omits id; Catalog allocates it and returns Location. |
| Book representation | Basic BookDto fields. | Also returns authorName and categoryName. |
| Lookup representations | Author/category ID and name arrays. | Author objects additionally contain nullable birthDate and nationality. |
| Internal payment request | totalInCentimes. | amountInCentimes. |
| Internal payment response | outcome APPROVED / REFUSED. | status APPROVED / REFUSED and optional reference. |
| Cart/customer-order access | Routes labelled customer. | Gateway accepts both authenticated CUSTOMER and ADMIN. |
| Authentication response | Access token, userId and role. | Also returns refreshToken and both expiration timestamps; refresh/logout routes are implemented extensions. |
| Author/category writes | Guide exposes lookup reads and admin book writes. | POST /admin/authors and /admin/categories are implemented extensions. |
| Unknown route codes | Consistent shared error handling is the goal. | Gateway/Catalog use ROUTE_NOT_FOUND; Order/Inventory use NOT_FOUND for their own unknown routes. |
| Direct identity error | Shared UNAUTHENTICATED meaning. | Gateway/Auth use UNAUTHENTICATED; Order uses UNAUTHORIZED for invalid/missing trusted identity. |

## 2. Known limitations

| Implemented behavior / limitation | Proposed alignment, not implemented here |
|---|---|
| Auth and Catalog writes strictly reject unknown/duplicate fields; Order and Inventory do not enforce all the same parsing rules. | Agree on consistent JSON validation before changing the handlers. |
| Gateway/Auth use UNAUTHENTICATED; Order's direct identity error uses UNAUTHORIZED. | Standardize error codes across services. |
| Gateway forwards correlation IDs, but Order's outbound HTTP clients do not propagate the incoming ID to their dependencies. | Pass correlation context into Order's Catalog/Inventory/Payment clients. |
| JavaFX admin writes, stock, cart, checkout and order-history requests use the shared SessionTokens coordinator; purchase/stock controllers access it through LoginCalls. | Keep refresh/retry behavior centralized when adding protected operations. |
| Both authenticated roles can use cart/customer-order routes. | Confirm this access policy with the team; document any agreed role restriction before implementation. |
| Checkout may return 201 with a FAILED order, or 202 with OUTCOME_UNKNOWN. | Preserve status inspection in clients; agree before changing HTTP outcome semantics. |
| Catalog and Inventory are published on localhost in development and trust identity headers. | Remove the host port mappings for demo and production (see [api-internal.md](api-internal.md#1-deployment-security-boundary)). |
| Gateway `/health` does not aggregate downstream health. | Deployment checks every service's health endpoint separately. |

## 3. Remaining verification and alignment tasks

| Task | Goal | Verification |
|---|---|---|
| Verify automatic refresh through the full stack. | Confirm existing SessionTokens integration across stock, cart, checkout and order-history screens. | Use an expired access token; verify one refresh and no duplicate write. |
| Propagate the incoming correlation ID through Order's outbound Catalog, Inventory and Payment calls. | Preserve one trace across service boundaries. | Confirm the same ID in downstream requests and logs. |
| Align shared authentication/route error codes. | Give clients consistent error codes across services. | Update handlers, tests and the API contract together. |
| Run the implemented two-book purchase acceptance test through the composed Gateway. | Verify registration, purchase, order history and remaining stock. | RegisterAndBuyBooksIT exists; run it with E2E_GATEWAY_URL against a running stack. Its presence does not establish a successful full-stack run. |

## 4. Manual examples (PowerShell)

These commands target an already running local stack. Replace the sample
credentials with an existing account.

| Example | Needs |
|---|---|
| Login | An existing account. |
| Catalog search | Nothing; the route is public. |
| Cart and order history | An access token from login. |
| Admin stock | An access token from a provisioned ADMIN account. |

### Login

The first command prints the full response with headers. The second captures the
access token automatically.

```powershell
'{"email":"customer@example.com","password":"a long bookstore password"}' |
  curl.exe -i -H "Content-Type: application/json" --data-binary '@-' "http://localhost:8080/auth/login"

$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/auth/login" `
  -ContentType "application/json" `
  -Body '{"email":"customer@example.com","password":"a long bookstore password"}'
$accessToken = $login.token
```

### Catalog search

```powershell
curl.exe -i --get --data-urlencode "title=Clean Code" "http://localhost:8080/books"
```

### Cart and order history

```powershell
curl.exe -i -H "Authorization: Bearer $accessToken" "http://localhost:8080/cart"
curl.exe -i -H "Authorization: Bearer $accessToken" "http://localhost:8080/orders"
```

### Admin stock

Replace the illustrative book ID with an ID from Catalog. This example reads stock
and does not create or alter it.

```powershell
$adminToken = '<access-token from admin login>'
curl.exe -i -H "Authorization: Bearer $adminToken" "http://localhost:8080/admin/stock/27"
```
