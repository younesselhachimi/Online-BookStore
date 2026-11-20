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
