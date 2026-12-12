## HTTP communication

We will use Java 17's `com.sun.net.httpserver.HttpServer` to receive
HTTP requests and `java.net.http.HttpClient` to send them. We will
use Gson to convert between Java objects and JSON.

- The Gateway receives JavaFX requests and forwards them to the services.
- Auth, Catalog, Inventory, and Order expose their endpoints with HttpServer.
- Order uses HttpClient for synchronous calls to Inventory and simulated Payment.
- JavaFX calls the Gateway from a background task to keep the UI responsive.
- Each backend exposes `GET /health` for deployment checks.

Gson is shown in the Lecture 6 Design Patterns Maven example.
The HTTP server and client APIs ship with JDK 17.

## Catalog Builder validation

Author and Book Builders use IllegalStateException when required values are
missing (null), including IDs when build() is called. They use
IllegalArgumentException for invalid supplied values, such as blank names or
titles and negative prices. Optional author details may remain null.

validate() checks creation data before a database-generated ID is available;
build() also requires the ID. Service methods validate their arguments and
references with IllegalArgumentException before asking repositories to save.

## Checkout failure rules

Order, Inventory, and Payment have separate databases, so checkout cannot use
one local transaction. `CheckoutService` saves the order status after every
step, so the database always shows how far a checkout got.

The order id is the key for every remote call. Inventory accepts one
reservation per order id and only confirms or releases a held reservation.
The simulated Payment service must return the same result when the same order
id is paid again. A retry therefore never reserves twice or charges twice.

Client adapters throw `ServiceUnavailableException` when a service cannot be
reached or does not answer in time.

| Situation | Result |
| --- | --- |
| Empty or missing cart | `EmptyCartException`; no order is created. |
| Catalog unavailable while pricing | The exception propagates; no order, no reservation. |
| Customer already has a PENDING, RESERVED, or OUTCOME_UNKNOWN order | `CheckoutInProgressException`; nothing is reserved or paid. |
| Out of stock | FAILED; payment is never called. |
| Inventory unavailable or unclear during reserve | OUTCOME_UNKNOWN; payment is never called. |
| Payment refused | Stock is released, then FAILED. |
| Payment refused and release fails | FAILED with "Stock release pending"; the customer was not charged. |
| Payment unavailable or timed out | OUTCOME_UNKNOWN; payment is not repeated and stock is not released. |
| Payment approved but Inventory confirm fails | OUTCOME_UNKNOWN; the cart is kept. |
| Order status cannot be saved | The exception propagates and checkout stops. The saved status stays at the last completed step. |
| Payment approved and stock confirmed | CONFIRMED with the payment reference; the cart is deleted. |

A timeout is never treated as a refusal, because the remote side may have done
the work. An uncertain order is never reported as CONFIRMED. OUTCOME_UNKNOWN
orders block new checkouts by the same customer until they are resolved, which
prevents a second charge. Resolving them, for example by asking Payment again
with the same order id, is left to a later recovery step.
