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