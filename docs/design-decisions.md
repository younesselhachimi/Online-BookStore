# Design decisions

## HTTP transport and JSON

The project uses Java 17's `com.sun.net.httpserver.HttpServer` to receive HTTP requests, `java.net.http.HttpClient` to send them, and Gson to encode and decode JSON payloads.

| Component | Use |
|---|---|
| API Gateway | Receive JavaFX requests, validate tokens through Auth, and forward requests to the owning service with the correlation ID. |
| Auth, Catalog, Inventory, and Order | Expose service routes and a `GET /health` endpoint with `HttpServer`. |
| Order | Use `HttpClient.send()` for synchronous calls to Catalog, Inventory, and the simulated Payment endpoint. |
| JavaFX client | Call the Gateway with `HttpClient` from a background task so the UI remains responsive. |

Both HTTP APIs ship with JDK 17. Add Gson to the Maven modules that serialize or deserialize JSON when implementing their HTTP adapters. The Design Patterns lecture shows Gson and its Maven dependency. The Software Engineering outline covers API design and microservices. The project team selected the JDK HTTP APIs.

Keep HTTP and JSON in handlers and client adapters. For example, the Catalog handler for `GET /books/{id}` calls the existing `CatalogService.findBookById(long id)` and serializes the response. Repositories use JDBC as covered in Lecture 10.
