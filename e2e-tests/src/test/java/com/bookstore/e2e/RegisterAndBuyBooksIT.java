package com.bookstore.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class RegisterAndBuyBooksIT {
    private static final String PASSWORD = "long bookstore password";

    private static String gateway;
    private static String catalog;
    private static String inventory;

    private final HttpClient http = HttpClient.newHttpClient();
    private final String run = UUID.randomUUID().toString().substring(0, 8);

    @BeforeAll
    static void readStackAddresses() {
        gateway = setting("E2E_GATEWAY_URL", null);
        assumeTrue(gateway != null, "Set E2E_GATEWAY_URL to run the purchase scenario against a running stack.");
        catalog = setting("E2E_CATALOG_URL", "http://localhost:8081");
        inventory = setting("E2E_INVENTORY_URL", "http://localhost:8082");
    }

    @Test
    void customerRegistersAndBuysTwoBooks() throws Exception {
        long dune = createBook("Dune " + run, 1250);
        long emma = createBook("Emma " + run, 800);
        setStock(dune, 5);
        setStock(emma, 3);

        String token = registerAndLogin("buyer-" + run + "@example.com");

        expect(200, send(gateway, "POST", "/cart/items", "{\"bookId\":" + dune + ",\"quantity\":2}", bearer(token)));
        expect(200, send(gateway, "POST", "/cart/items", "{\"bookId\":" + emma + ",\"quantity\":1}", bearer(token)));
        JsonObject cart = object(expect(200, send(gateway, "GET", "/cart", null, bearer(token))));
        assertEquals(2, cart.getAsJsonArray("items").size());

        JsonObject order = object(expect(201, send(gateway, "POST", "/orders", null, bearer(token))));
        assertEquals("CONFIRMED", order.get("status").getAsString());
        assertEquals(2 * 1250 + 800, order.get("totalInCentimes").getAsLong());
        assertTrue(order.get("paymentReference").getAsString().startsWith("PAY-"));
        long orderId = order.get("id").getAsLong();

        JsonArray history = array(expect(200, send(gateway, "GET", "/orders", null, bearer(token))));
        assertEquals(1, history.size());
        assertEquals(orderId, history.get(0).getAsJsonObject().get("id").getAsLong());
        assertEquals(0, object(expect(200, send(gateway, "GET", "/cart", null, bearer(token))))
                .getAsJsonArray("items").size());

        assertStock(dune, 3);
        assertStock(emma, 2);
    }

    @Test
    void internalRoutesAreNotReachableThroughTheGateway() throws Exception {
        String token = registerAndLogin("curious-" + run + "@example.com");

        HttpResponse<String> payment = send(gateway, "POST", "/internal/payments",
                "{\"orderId\":1,\"amountInCentimes\":1}", bearer(token));
        HttpResponse<String> reservation = send(gateway, "POST", "/internal/reservations",
                "{\"orderId\":1,\"items\":[]}", bearer(token));

        assertEquals(404, payment.statusCode());
        assertEquals(404, reservation.statusCode());
    }

    private String registerAndLogin(String email) throws Exception {
        String credentials = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}";
        expect(201, send(gateway, "POST", "/auth/register", credentials));
        return object(expect(200, send(gateway, "POST", "/auth/login", credentials))).get("token").getAsString();
    }

    private long createBook(String title, long priceInCentimes) throws Exception {
        JsonObject category = object(expect(201, send(catalog, "POST", "/admin/categories",
                "{\"name\":\"E2E " + title + "\"}", admin())));
        JsonObject author = object(expect(201, send(catalog, "POST", "/admin/authors",
                "{\"name\":\"Author of " + title + "\",\"differentPerson\":true}", admin())));
        long authorId = author.getAsJsonObject("createdAuthor").get("id").getAsLong();
        String book = "{\"title\":\"" + title + "\",\"authorId\":" + authorId
                + ",\"categoryId\":" + category.get("id").getAsLong()
                + ",\"priceInCentimes\":" + priceInCentimes + "}";
        return object(expect(201, send(catalog, "POST", "/admin/books", book, admin()))).get("id").getAsLong();
    }

    private void setStock(long bookId, int onHand) throws Exception {
        expect(200, send(inventory, "PUT", "/admin/stock/" + bookId, "{\"onHand\":" + onHand + "}", admin()));
    }

    private void assertStock(long bookId, int expected) throws Exception {
        JsonObject stock = object(expect(200, send(inventory, "GET", "/admin/stock/" + bookId, null, admin())));
        assertEquals(expected, stock.get("onHand").getAsInt(), "on hand of book " + bookId);
        assertEquals(expected, stock.get("available").getAsInt(), "available of book " + bookId);
    }

    private HttpResponse<String> send(String base, String method, String path, String body, String... headers)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .header("X-Correlation-Id", "e2e-" + run)
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (headers.length > 0)
            request.headers(headers);
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> expect(int status, HttpResponse<String> response) {
        assertEquals(status, response.statusCode(),
                response.request().method() + " " + response.request().uri() + " answered " + response.body());
        return response;
    }

    private static String[] bearer(String token) {
        return new String[] {"Authorization", "Bearer " + token};
    }

    private static String[] admin() {
        return new String[] {"X-User-Id", "1", "X-User-Role", "ADMIN"};
    }

    private static JsonObject object(HttpResponse<String> response) {
        return parse(response).getAsJsonObject();
    }

    private static JsonArray array(HttpResponse<String> response) {
        return parse(response).getAsJsonArray();
    }

    private static JsonElement parse(HttpResponse<String> response) {
        return JsonParser.parseString(response.body());
    }

    private static String setting(String name, String fallback) {
        String value = System.getProperty(name, System.getenv(name));
        return value == null || value.isBlank() ? fallback : value;
    }
}
