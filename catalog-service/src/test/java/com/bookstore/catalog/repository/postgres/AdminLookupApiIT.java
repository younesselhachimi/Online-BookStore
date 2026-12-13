package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.CatalogApplication;
import com.bookstore.catalog.config.DatabaseConnection;
import com.google.gson.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.net.URI;
import java.net.http.*;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminLookupApiIT extends CatalogTestDatabase {
    private HttpServer server;
    private DatabaseConnection database;
    private PostgresAuthorRepository authors;
    private PostgresCategoryRepository categories;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach void start() throws Exception {
        database = spy(reset());
        authors = new PostgresAuthorRepository(database);
        categories = new PostgresCategoryRepository(database);
        server = CatalogApplication.start(database, 0);
    }
    @AfterEach void stop() { if (server != null) server.stop(0); }

    @Test void createsAndReusesAnAuthorWithoutDuplicatingRows() throws Exception {
        String body = "{\"name\":\"Robert C. Martin\",\"birthDate\":\"1952-12-05\",\"nationality\":\"American\"}";
        var created = post("/admin/authors", body);
        assertEquals(201, created.statusCode());
        JsonObject author = json(created).getAsJsonObject("createdAuthor");
        assertEquals("1952-12-05", author.get("birthDate").getAsString());
        var reused = post("/admin/authors", body);
        assertEquals(200, reused.statusCode());
        assertEquals(author, json(reused).getAsJsonObject("reusedAuthor"));
        assertEquals(1, authors.findAll().size());
    }

    @Test void returnsCandidatesThenCreatesADifferentPersonAfterConfirmation() throws Exception {
        var existing = authors.addIfNameAbsent("Same Name", null, null).createdAuthor();
        var category = categories.add("Books");
        new PostgresBookRepository(database).add("Original", existing, category, 0, null);
        var candidates = post("/admin/authors", "{\"name\":\"Same Name\"}");
        assertEquals(200, candidates.statusCode());
        assertEquals(existing.getId(), json(candidates).getAsJsonArray("matches").get(0).getAsJsonObject().get("id").getAsLong());
        assertEquals(1, authors.findAll().size());
        var created = post("/admin/authors", "{\"name\":\"Same Name\",\"differentPerson\":true}");
        assertEquals(201, created.statusCode());
        assertNotEquals(existing.getId(), json(created).getAsJsonObject("createdAuthor").get("id").getAsLong());
        assertEquals(2, authors.findAll().size());
    }

    @Test void returnsAllEligibleDuplicatesInsteadOfSelectingOne() throws Exception {
        try (var connection = database.getConnection(); var statement = connection.createStatement()) {
            statement.executeUpdate("INSERT INTO authors(name) VALUES ('Same Name'), ('Same Name')");
        }
        var result = post("/admin/authors", "{\"name\":\"Same Name\"}");
        assertEquals(200, result.statusCode());
        assertEquals(2, json(result).getAsJsonArray("matches").size());
        assertEquals(2, authors.findAll().size());
    }

    @Test void createsCategoryAndRejectsCaseInsensitiveDuplicate() throws Exception {
        var result = post("/admin/categories", "{\"name\":\" Programming \"}");
        assertEquals(201, result.statusCode());
        assertEquals("Programming", json(result).get("name").getAsString());
        assertTrue(json(result).get("id").getAsLong() > 0);
        var duplicate = post("/admin/categories", "{\"name\":\"programming\"}");
        assertEquals(409, duplicate.statusCode());
        assertEquals("CONFLICT", json(duplicate).get("code").getAsString());
        assertEquals(1, categories.findAll().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{}", "{name:'x'}", "{\"name\":1}", "{\"name\":\" \"}",
            "{\"name\":\"x\",\"name\":\"y\"}", "{\"name\":\"x\",\"unknown\":1}",
            "{\"name\":\"x\"} {}", "{\"name\":\"\\u0000\"}"})
    void rejectsInvalidBodiesWithoutWriting(String body) throws Exception {
        assertEquals(400, post("/admin/authors", body).statusCode());
        assertEquals(400, post("/admin/categories", body).statusCode());
        assertTrue(authors.findAll().isEmpty());
        assertTrue(categories.findAll().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"name\":\"x\",\"birthDate\":\"bad\"}", "{\"name\":\"x\",\"birthDate\":\"2999-01-01\"}",
            "{\"name\":\"x\",\"nationality\":3}", "{\"name\":\"x\",\"differentPerson\":\"true\"}",
            "{\"name\":\"x\",\"differentPerson\":null}"})
    void rejectsInvalidAuthorDetails(String body) throws Exception {
        assertEquals(400, post("/admin/authors", body).statusCode());
        assertTrue(authors.findAll().isEmpty());
    }

    @ParameterizedTest @ValueSource(strings = {"/admin/authors", "/admin/categories"})
    void checksMethodRoleTypePathsAndDatabaseFailures(String path) throws Exception {
        assertEquals(403, send("POST", path, "{}", "CUSTOMER", "application/json").statusCode());
        assertEquals(403, send("POST", path, "{}", null, "application/json").statusCode());
        var method = send("GET", path, "", "ADMIN", null);
        assertEquals(405, method.statusCode());
        assertEquals("POST", method.headers().firstValue("Allow").orElseThrow());
        assertEquals(415, send("POST", path, "{}", "ADMIN", "text/plain").statusCode());
        assertEquals(415, send("POST", path, "{}", "ADMIN", null).statusCode());
        assertEquals(404, post(path + "/extra", "{}").statusCode());
        assertTrue(authors.findAll().isEmpty());
        assertTrue(categories.findAll().isEmpty());
        doThrow(new SQLException("private database detail")).when(database).getConnection();
        var failed = post(path, "{\"name\":\"Valid\"}");
        assertEquals(503, failed.statusCode());
        assertEquals("SERVICE_UNAVAILABLE", json(failed).get("code").getAsString());
        assertEquals("lookup-test", json(failed).get("correlationId").getAsString());
        assertFalse(failed.body().contains("private database detail"));
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return send("POST", path, body, "ADMIN", "application/json; charset=UTF-8");
    }
    private HttpResponse<String> send(String method, String path, String body, String role, String type) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + server.getAddress().getPort() + path))
                .header("X-Correlation-Id", "lookup-test").method(method, HttpRequest.BodyPublishers.ofString(body));
        if (role != null) request.header("X-User-Role", role);
        if (type != null) request.header("Content-Type", type);
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
    private JsonObject json(HttpResponse<String> response) { return JsonParser.parseString(response.body()).getAsJsonObject(); }
}
