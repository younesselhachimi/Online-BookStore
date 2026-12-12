package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.CatalogApplication;
import com.bookstore.catalog.api.BookResponse;
import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Book;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminBookApiIT extends CatalogTestDatabase {

    private final HttpClient client = HttpClient.newHttpClient();
    private final Gson gson = new GsonBuilder().serializeNulls().create();
    private HttpServer server;
    private DatabaseConnection database;
    private PostgresBookRepository books;
    private Book original;
    private String base;
    private String validBody;
    private String originalJson;

    @BeforeEach
    void setUp() throws Exception {
        database = spy(CatalogTestDatabase.reset());
        books = new PostgresBookRepository(database);
        var author = new PostgresAuthorRepository(database)
                .addIfNameAbsent("Ahmed Hassan", null, null).createdAuthor();
        var category = new PostgresCategoryRepository(database).add("Programming");
        original = books.add("Original", author, category, 12000L, "original.jpg");
        originalJson = gson.toJson(BookResponse.from(books.findById(original.getId())));
        validBody = """
                {"title":"Java illustré","authorId":%d,"categoryId":%d,
                 "priceInCentimes":0,"coverReference":null}
                """.formatted(author.getId(), category.getId());
        server = CatalogApplication.start(database, 0);
        base = "http://localhost:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void createsAndReadsBackABookWithAnOmittedCover() throws Exception {
        JsonObject body = JsonParser.parseString(validBody).getAsJsonObject();
        body.remove("coverReference");

        var response = write("POST", "/admin/books", body.toString(), "ADMIN", "application/json");

        assertEquals(201, response.statusCode());
        JsonObject saved = JsonParser.parseString(response.body()).getAsJsonObject();
        String location = response.headers().firstValue("Location").orElseThrow();
        assertEquals("/books/" + saved.get("id").getAsLong(), location);
        assertEquals("Java illustré", saved.get("title").getAsString());
        assertEquals(0L, saved.get("priceInCentimes").getAsLong());
        assertTrue(saved.get("coverReference").isJsonNull());
        assertEquals(response.body(), get(location));
    }

    @Test
    void updatesABookAndClearsItsCover() throws Exception {
        var response = write("PUT", "/admin/books/" + original.getId(), validBody,
                "ADMIN", "application/json; charset=utf-8");

        assertEquals(200, response.statusCode());
        assertEquals(response.body(), get("/books/" + original.getId()));
        Book updated = books.findById(original.getId());
        assertEquals("Java illustré", updated.getTitle());
        assertEquals(0L, updated.getPriceInCentimes());
        assertNull(updated.getCoverReference());
        assertEquals(1, books.search(null, null, null).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{", "{}", "{title:'Java'}",
            "{\"title\":\"First\",\"title\":\"Second\"}",
            "{\"title\":null,\"title\":\"Second\"}", "{} {}", "{\"title\":\"Java\",}"})
    void rejectsInvalidJsonAndDuplicateKeys(String body) throws Exception {
        assertRejectedWrites(body, "ADMIN", "application/json", 400);
    }

    @Test
    void rejectsMalformedOtherwiseValidRequests() throws Exception {
        assertRejectedWrites(validBody.replace("\"title\":", "title:"), "ADMIN", "application/json", 400);
        assertRejectedWrites(validBody.replace("{", "{/* comment */"), "ADMIN", "application/json", 400);
        assertRejectedWrites(validBody + " {}", "ADMIN", "application/json", 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"First\"", "null"})
    void rejectsDuplicateFieldsInOtherwiseValidRequests(String firstTitle) throws Exception {
        String body = validBody.replace("\"title\":", "\"title\":" + firstTitle + ",\"title\":");

        assertRejectedWrites(body, "ADMIN", "application/json", 400);
    }

    @ParameterizedTest
    @CsvSource(value = {
            "title|'null'", "title|'\"   \"'", "title|'\"\\u00a0\"'",
            "title|'\"Java\\u0000\"'", "title|42",
            "authorId|null", "authorId|0", "authorId|-1", "authorId|'\"1\"'",
            "authorId|1.5", "authorId|9223372036854775808", "authorId|999",
            "categoryId|null", "categoryId|0", "categoryId|999", "categoryId|[]",
            "priceInCentimes|null", "priceInCentimes|-1", "priceInCentimes|'\"100\"'",
            "priceInCentimes|1.5", "priceInCentimes|9223372036854775808",
            "coverReference|42", "coverReference|'\"bad\\u0000cover\"'", "unknown|true"
    }, delimiter = '|')
    void rejectsInvalidFields(String field, String value) throws Exception {
        JsonObject body = JsonParser.parseString(validBody).getAsJsonObject();
        body.add(field, JsonParser.parseString(value));

        assertRejectedWrites(body.toString(), "ADMIN", "application/json", 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"title", "authorId", "categoryId", "priceInCentimes"})
    void rejectsMissingRequiredFields(String field) throws Exception {
        JsonObject body = JsonParser.parseString(validBody).getAsJsonObject();
        body.remove(field);

        assertRejectedWrites(body.toString(), "ADMIN", "application/json", 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-1", "9223372036854775808"})
    void rejectsInvalidPathIds(String id) throws Exception {
        assertEquals(400, write("PUT", "/admin/books/" + id, validBody,
                "ADMIN", "application/json").statusCode());
        assertUnchanged();
    }

    @Test
    void reportsAMissingBook() throws Exception {
        assertEquals(404, write("PUT", "/admin/books/999", validBody,
                "ADMIN", "application/json").statusCode());
        assertUnchanged();
    }

    @Test
    void rejectsMissingRolesAndWrongContentTypes() throws Exception {
        assertRejectedWrites(validBody, null, "application/json", 403);
        assertRejectedWrites(validBody, "CUSTOMER", "application/json", 403);
        assertRejectedWrites(validBody, "ADMIN", null, 415);
        assertRejectedWrites(validBody, "ADMIN", "text/plain", 415);
    }

    @Test
    void rejectsUnknownRoutesAndWrongMethods() throws Exception {
        assertEquals(404, write("POST", "/admin/books/1/extra", validBody,
                "ADMIN", "application/json").statusCode());
        var collection = write("PUT", "/admin/books", validBody, "ADMIN", "application/json");
        var detail = write("POST", "/admin/books/1", validBody, "ADMIN", "application/json");
        assertEquals(405, collection.statusCode());
        assertEquals("POST", collection.headers().firstValue("Allow").orElseThrow());
        assertEquals(405, detail.statusCode());
        assertEquals("PUT", detail.headers().firstValue("Allow").orElseThrow());
        assertUnchanged();
    }

    @Test
    void returnsGenericErrorsWhenPostgreSqlFails() throws Exception {
        doThrow(new SQLException("Private database details")).when(database).getConnection();
        var create = write("POST", "/admin/books", validBody, "ADMIN", "application/json");
        var edit = write("PUT", "/admin/books/" + original.getId(), validBody, "ADMIN", "application/json");
        assertEquals(503, create.statusCode());
        assertEquals(503, edit.statusCode());
        assertEquals("Catalog is temporarily unavailable",
                JsonParser.parseString(create.body()).getAsJsonObject().get("message").getAsString());
        assertEquals(create.body(), edit.body());
        doCallRealMethod().when(database).getConnection();
        assertUnchanged();
    }

    private void assertRejectedWrites(String body, String role, String contentType, int status) throws Exception {
        assertEquals(status, write("POST", "/admin/books", body, role, contentType).statusCode());
        assertEquals(status, write("PUT", "/admin/books/" + original.getId(), body, role, contentType).statusCode());
        assertUnchanged();
    }

    private void assertUnchanged() {
        assertEquals(1, books.search(null, null, null).size());
        assertEquals(originalJson, gson.toJson(BookResponse.from(books.findById(original.getId()))));
    }

    private String get(String path) throws Exception {
        var response = client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        return response.body();
    }

    private HttpResponse<String> write(String method, String path, String body,
                                       String role, String contentType) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base + path))
                .header("X-Correlation-Id", "catalog-write-test")
                .method(method, HttpRequest.BodyPublishers.ofString(body));
        if (role != null) {
            request.header("X-User-Role", role);
        }
        if (contentType != null) {
            request.header("Content-Type", contentType);
        }
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals("catalog-write-test", response.headers().firstValue("X-Correlation-Id").orElseThrow());
        if (response.statusCode() >= 400) {
            var error = JsonParser.parseString(response.body()).getAsJsonObject();
            assertEquals(3, error.size());
            assertEquals("catalog-write-test", error.get("correlationId").getAsString());
            String code = switch (response.statusCode()) {
                case 400 -> "INVALID_INPUT";
                case 403 -> "FORBIDDEN";
                case 405 -> "METHOD_NOT_ALLOWED";
                case 415 -> "UNSUPPORTED_MEDIA_TYPE";
                case 503 -> "SERVICE_UNAVAILABLE";
                default -> path.matches("/admin/books/[0-9]+") ? "BOOK_NOT_FOUND" : "ROUTE_NOT_FOUND";
            };
            assertEquals(code, error.get("code").getAsString());
        }
        return response;
    }
}
