package com.bookstore.client;

import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.api.GatewayClient;
import com.bookstore.client.model.BookInput;
import com.bookstore.client.adapter.MadPriceAdapter;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class CatalogApiTest {
    private static final String BOOK = """
            {"id":1,"title":"Java illustré","authorId":3,"authorName":"Test author",
             "categoryId":2,"categoryName":"Programming","priceInCentimes":12000,"coverReference":null}
            """;
    private HttpServer server;
    private CatalogApi catalog;
    private String response = "[" + BOOK + "," + BOOK.replace("\"id\":1", "\"id\":27") + "]";
    private int status = 200;
    private String requestedUri, authorization, requestedMethod, requestedBody;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            try {
                requestedUri = exchange.getRequestURI().toString();
                authorization = exchange.getRequestHeaders().getFirst("Authorization");
                requestedMethod = exchange.getRequestMethod();
                requestedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally { exchange.close(); }
        });
        server.start();
        catalog = new CatalogApi(new GatewayClient(URI.create("http://localhost:" + server.getAddress().getPort())));
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void keepsSameTitleBooksDistinctAndFormatsCentimesAsMad() throws Exception {
        var books = catalog.listBooks(null);
        assertEquals(2, books.size());
        assertEquals(books.get(0).title(), books.get(1).title());
        assertEquals(1, books.get(0).id());
        assertEquals(27, books.get(1).id());
        assertEquals("Java illustré", books.get(0).title());
        assertEquals("120.00", books.get(0).formattedPrice());
        assertNull(books.get(0).coverReference());
        assertNull(authorization);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL|/books", "'   '|/books", "' Java & café '|/books?title=Java+%26+caf%C3%A9"},
            delimiter = '|', nullValues = "NULL")
    void encodesSearchTextAndOmitsBlankTitles(String title, String expected) throws Exception {
        catalog.listBooks(title);
        assertEquals(expected, requestedUri);
    }

    @ParameterizedTest
    @CsvSource(value = {"NULL|27|2|/books?authorId=27&categoryId=2",
            "Java & café|27|2|/books?title=Java+%26+caf%C3%A9&authorId=27&categoryId=2",
            "NULL|27|NULL|/books?authorId=27", "NULL|NULL|2|/books?categoryId=2"},
            delimiter = '|', nullValues = "NULL")
    void combinesTitleAndIdentityFilters(String title, Long author, Long category, String expected) throws Exception {
        catalog.listBooks(title, author, category);
        assertEquals(expected, requestedUri);
        assertNull(authorization);
    }

    @ParameterizedTest
    @CsvSource({"0,2", "-1,2", "27,0", "27,-1"})
    void rejectsInvalidFilterIdsBeforeCallingGateway(Long author, Long category) {
        assertThrows(IllegalArgumentException.class, () -> catalog.listBooks(null, author, category));
        assertNull(requestedUri);
    }

    @Test
    void emptySearchResultsDifferFromMissingBookErrors() throws Exception {
        response = "[]";
        assertTrue(catalog.listBooks("Unknown").isEmpty());
        status = 404;
        response = "{\"code\":\"BOOK_NOT_FOUND\",\"message\":\"Missing\",\"correlationId\":\"catalog-test\"}";
        assertEquals(404, assertThrows(GatewayClient.GatewayException.class, () -> catalog.getBook(27)).getStatusCode());
        assertEquals("/books/27", requestedUri);
    }

    @Test
    void fetchesDetailsUsingTheSelectedBookId() throws Exception {
        response = BOOK.replace("\"id\":1", "\"id\":27");
        assertEquals(27, catalog.getBook(27).id());
        assertEquals("/books/27", requestedUri);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void rejectsInvalidIdsBeforeSendingHttp(long id) {
        assertThrows(IllegalArgumentException.class, () -> catalog.getBook(id));
        assertNull(requestedUri);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "[null]", "{}", "[{}]"})
    void rejectsInvalidCatalogResponses(String body) {
        response = body;
        assertThrows(IOException.class, () -> catalog.listBooks(null));
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 503})
    void preservesServiceFailures(int httpStatus) {
        status = httpStatus;
        response = "{\"code\":\"SERVICE_UNAVAILABLE\",\"message\":\"Unavailable\",\"correlationId\":\"catalog-test\"}";
        var error = assertThrows(GatewayClient.GatewayException.class, () -> catalog.listBooks(null));
        assertEquals(httpStatus, error.getStatusCode());
        assertEquals("catalog-test", error.getCorrelationId());
    }

    @Test
    void loadsDistinctSameNameAuthorChoicesAndCategories() throws Exception {
        response = "[{\"id\":12,\"name\":\"Ahmed\"},{\"id\":27,\"name\":\"Ahmed\",\"birthDate\":\"1980-01-01\"}]";
        var authors = catalog.listAuthors();
        assertEquals("/authors", requestedUri);
        assertEquals(12, authors.get(0).id());
        assertEquals(27, authors.get(1).id());
        assertNotEquals(authors.get(0).toString(), authors.get(1).toString());
        response = "[{\"id\":2,\"name\":\"Programming\"}]";
        assertEquals(2, catalog.listCategories().get(0).id());
        assertEquals("/categories", requestedUri);
        response = "[]";
        assertTrue(catalog.listAuthors().isEmpty());
        assertTrue(catalog.listCategories().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT"})
    void writesSelectedAuthorIdAndConvertedMadWithBearerToken(String method) throws Exception {
        status = method.equals("POST") ? 201 : 200;
        response = BOOK.replace("\"authorId\":3", "\"authorId\":27").replace("12000", "12050");
        long centimes = new MadPriceAdapter(new BigDecimal("120.50")).getCentimes();
        var input = new BookInput("New book", 27, 2, centimes, " ");
        var saved = method.equals("POST") ? catalog.addBook(input, "A".repeat(43))
                : catalog.editBook(1, input, "A".repeat(43));
        assertEquals(method, requestedMethod);
        assertEquals(method.equals("POST") ? "/admin/books" : "/admin/books/1", requestedUri);
        assertEquals("Bearer " + "A".repeat(43), authorization);
        var body = JsonParser.parseString(requestedBody).getAsJsonObject();
        assertEquals(27, body.get("authorId").getAsLong());
        assertEquals(12050, body.get("priceInCentimes").getAsLong());
        assertFalse(body.has("coverReference"));
        assertEquals(27, saved.authorId());
        assertEquals(12050, saved.priceInCentimes());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 503})
    void preservesAdminWriteErrors(int httpStatus) {
        status = httpStatus;
        response = "{\"code\":\"TEST_ERROR\",\"correlationId\":\"admin-client-test\"}";
        var input = new BookInput("Title", 3, 2, 0, null);
        assertEquals(httpStatus, assertThrows(GatewayClient.GatewayException.class,
                () -> catalog.addBook(input, "A".repeat(43))).getStatusCode());
        assertEquals(httpStatus, assertThrows(GatewayClient.GatewayException.class,
                () -> catalog.editBook(1, input, "A".repeat(43))).getStatusCode());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " "})
    void requiresAnAccessTokenBeforeSendingAWrittenRequest(String token) {
        var input = new BookInput("Title", 3, 2, 0, null);
        assertThrows(IllegalArgumentException.class, () -> catalog.addBook(input, token));
        assertThrows(IllegalArgumentException.class, () -> catalog.editBook(1, input, token));
        assertNull(requestedUri);
    }

    @Test
    void rejectsUnexpectedEditedBookIdsAndEmptySaveResponses() {
        response = BOOK;
        var input = new BookInput("Title", 3, 2, 0, null);
        assertThrows(IOException.class, () -> catalog.editBook(27, input, "A".repeat(43)));
        response = "null";
        assertThrows(IOException.class, () -> catalog.addBook(input, "A".repeat(43)));
    }
}
