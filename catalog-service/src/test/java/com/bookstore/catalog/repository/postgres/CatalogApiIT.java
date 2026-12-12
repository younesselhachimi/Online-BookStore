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

class CatalogApiIT extends CatalogTestDatabase {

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
            "POST, /books, 405", "PUT, /books/42, 405",
            "POST, /authors, 405", "POST, /categories, 405",
            "GET, /authors/, 404", "GET, /categories/, 404",
            "GET, /authorshelf, 404", "GET, /categories/1/extra, 404"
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
        assertEquals("Catalog is temporarily unavailable",
                JsonParser.parseString(request("GET", "/books", 503))
                        .getAsJsonObject().get("message").getAsString());
    }

    @Test
    void listsAuthorsAndCategoriesWithOptionalDetails() throws Exception {
        var authors = new PostgresAuthorRepository(database);
        var categories = new PostgresCategoryRepository(database);
        var author = authors.addIfNameAbsent("Ahmed Hassan",
                java.time.LocalDate.of(1980, 5, 10), "Moroccan").createdAuthor();
        var secondAuthor = authors.add("Ahmed Hassan", null, null).createdAuthor();
        var category = categories.add("Programming");

        var authorRows = JsonParser.parseString(request("GET", "/authors", 200)).getAsJsonArray();

        assertEquals(2, authorRows.size());
        JsonObject first = authorRows.get(0).getAsJsonObject();
        assertEquals(author.getId(), first.get("id").getAsLong());
        assertEquals("Ahmed Hassan", first.get("name").getAsString());
        assertEquals("1980-05-10", first.get("birthDate").getAsString());
        assertEquals("Moroccan", first.get("nationality").getAsString());
        JsonObject second = authorRows.get(1).getAsJsonObject();
        assertEquals(secondAuthor.getId(), second.get("id").getAsLong());
        assertEquals("Ahmed Hassan", second.get("name").getAsString());
        assertTrue(second.get("birthDate").isJsonNull());
        assertTrue(second.get("nationality").isJsonNull());

        var categoryRows = JsonParser.parseString(request("GET", "/categories", 200)).getAsJsonArray();
        assertEquals(1, categoryRows.size());
        assertEquals(category.getId(), categoryRows.get(0).getAsJsonObject().get("id").getAsLong());
        assertEquals("Programming", categoryRows.get(0).getAsJsonObject().get("name").getAsString());
    }

    @ParameterizedTest
    @CsvSource({"/authors", "/categories"})
    void lookupRoutesReturnEmptyListsWhenNoRecordsExist(String path) throws Exception {
        assertEquals("[]", request("GET", path, 200));
    }

    @ParameterizedTest
    @CsvSource({"/authors", "/categories"})
    void lookupRoutesReportDatabaseFailures(String path) throws Exception {
        doThrow(new SQLException("Private database details")).when(database).getConnection();

        String body = request("GET", path, 503);

        assertEquals("Catalog is temporarily unavailable",
                JsonParser.parseString(body).getAsJsonObject().get("message").getAsString());
    }

    private String request(String method, String path, int expectedStatus) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) URI.create(
                "http://localhost:" + server.getAddress().getPort() + path).toURL().openConnection();
        connection.setRequestMethod(method);
        connection.setRequestProperty("X-Correlation-Id", "catalog-read-test");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try {
            assertEquals(expectedStatus, connection.getResponseCode());
            assertEquals("catalog-read-test", connection.getHeaderField("X-Correlation-Id"));
            if (expectedStatus == 405) {
                assertEquals("GET", connection.getHeaderField("Allow"));
            }
            if (path.equals("/health") && method.equals("GET") && expectedStatus == 200) {
                return "";
            }
            assertEquals("application/json; charset=UTF-8", connection.getContentType());
            try (var body = expectedStatus >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                String response = new String(body.readAllBytes(), StandardCharsets.UTF_8);
                if (expectedStatus >= 400) {
                    JsonObject error = JsonParser.parseString(response).getAsJsonObject();
                    assertEquals("catalog-read-test", error.get("correlationId").getAsString());
                    assertEquals(3, error.size());
                    assertNotNull(error.get("code"));
                    if (expectedStatus == 503) {
                        assertEquals("SERVICE_UNAVAILABLE", error.get("code").getAsString());
                    }
                    if (path.equals("/books/42") && expectedStatus == 404) {
                        assertEquals("BOOK_NOT_FOUND", error.get("code").getAsString());
                    }
                }
                return response;
            }
        } finally {
            connection.disconnect();
        }
    }
}
