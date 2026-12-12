package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.CatalogApplication;
import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.model.Book;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CatalogApiTest {

    private HttpServer server;
    private PostgresBookRepository books;
    private DatabaseConnection database;

    @BeforeEach
    void startServer() throws Exception {
        database = spy(CatalogTestDatabase.reset());
        books = new PostgresBookRepository(database);
        server = CatalogApplication.start(database, 0);
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "GET, /health, 200", "POST, /health, 405",
            "GET, /books?authorId=, 400", "GET, /books?authorId=abc, 400",
            "GET, /books?authorId=0, 400", "GET, /books?authorId=-1, 400",
            "GET, /books?categoryId=9223372036854775808, 400",
            "GET, /books?authorId=1&authorId=2, 400",
            "GET, /books?autherId=1, 400", "GET, /books?title=%00, 400",
            "GET, /books/abc, 400", "GET, /books/0, 400", "GET, /books/-1, 400",
            "GET, /books/42, 404", "GET, /books/, 404",
            "GET, /bookshelf, 404", "GET, /books/42/extra, 404",
            "POST, /books, 405", "PUT, /books/42, 405"
    })
    void returnsTheExpectedStatus(String method, String path, int status) throws Exception {
        request(method, path, status);
    }

    @Test
    void listsFiltersAndReadsBooksWithUtf8AndAnAbsentCover() throws Exception {
        assertEquals("[]", request("GET", "/books", 200));
        var author = new PostgresAuthorRepository(database)
                .addIfNameAbsent("Ahmed Hassan", null, null).createdAuthor();
        var category = new PostgresCategoryRepository(database).add("Programming");
        Book saved = books.add("Java illustré", author, category, 12000L, null);

        String listing = request("GET", "/books", 200);
        JsonObject detail = JsonParser.parseString(request("GET", "/books/" + saved.getId(), 200))
                .getAsJsonObject();

        assertEquals(detail, JsonParser.parseString(listing).getAsJsonArray().get(0));
        assertEquals("Java illustré", detail.get("title").getAsString());
        assertTrue(detail.get("coverReference").isJsonNull());
        assertEquals(listing, request("GET", "/books?title=JAVA%20illustr%C3%A9&authorId="
                + author.getId() + "&categoryId=" + category.getId(), 200));
        assertEquals(listing, request("GET", "/books?title=%20", 200));
        assertEquals("[]", request("GET", "/books?title=unknown", 200));
        assertEquals("[]", request("GET", "/books?authorId=999", 200));
    }

    @Test
    void reportsDatabaseFailuresWithoutExposingTheirDetails() throws Exception {
        doThrow(new SQLException("Private database details")).when(database).getConnection();

        request("GET", "/health", 503);
        assertEquals("Could not read the catalog",
                JsonParser.parseString(request("GET", "/books", 500))
                        .getAsJsonObject().get("message").getAsString());
    }

    private String request(String method, String path, int expectedStatus) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create(
                "http://localhost:" + server.getAddress().getPort() + path).toURL().openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try {
            assertEquals(expectedStatus, connection.getResponseCode());
            if (expectedStatus == 405) {
                assertEquals("GET", connection.getHeaderField("Allow"));
            }
            if (path.equals("/health") && method.equals("GET")) {
                return "";
            }
            assertEquals("application/json; charset=UTF-8", connection.getContentType());
            try (var body = expectedStatus >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                return new String(body.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }
}
