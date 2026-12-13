package com.bookstore.order.api;

import static com.bookstore.order.api.ApiServer.customer;
import static com.bookstore.order.api.ApiServer.object;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.bookstore.order.service.CartService;
import com.bookstore.order.service.FakeCatalogClient;
import com.bookstore.order.service.InMemoryCartRepository;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

class CartHandlerTest {
    private final InMemoryCartRepository carts = new InMemoryCartRepository();
    private final FakeCatalogClient catalog = new FakeCatalogClient();
    private ApiServer api;

    @BeforeEach
    void start() {
        catalog.addBook(7, "Dune", 1250);
        api = ApiServer.start(Map.of("/cart", new CartHandler(new CartService(carts, catalog), new Gson())));
    }

    @AfterEach
    void stop() {
        api.close();
    }

    @Test
    void emptyCartIsReturned() throws Exception {
        HttpResponse<String> response = api.send("GET", "/cart", null, customer(1));

        assertEquals(200, response.statusCode());
        assertEquals(1, object(response).get("customerId").getAsLong());
        assertEquals(0, object(response).getAsJsonArray("items").size());
    }

    @Test
    void addedItemIsInTheCart() throws Exception {
        HttpResponse<String> response = addDune(2);

        assertEquals(200, response.statusCode());
        JsonObject item = object(response).getAsJsonArray("items").get(0).getAsJsonObject();
        assertEquals(7, item.get("bookId").getAsLong());
        assertEquals(2, item.get("quantity").getAsInt());
        assertTrue(carts.findByCustomer(1).isPresent());
    }

    @Test
    void customerComesFromHeaderNotBody() throws Exception {
        api.send("POST", "/cart/items", "{\"customerId\":2,\"bookId\":7,\"quantity\":1}", customer(1));

        assertTrue(carts.findByCustomer(2).isEmpty());
        assertEquals(1, carts.findByCustomer(1).orElseThrow().getItems().size());
    }

    @Test
    void quantityIsUpdated() throws Exception {
        addDune(2);

        HttpResponse<String> response = api.send("PUT", "/cart/items/7", "{\"quantity\":5}", customer(1));

        assertEquals(200, response.statusCode());
        assertEquals(5, object(response).getAsJsonArray("items").get(0).getAsJsonObject()
                .get("quantity").getAsInt());
    }

    @Test
    void itemIsRemoved() throws Exception {
        addDune(2);

        HttpResponse<String> response = api.send("DELETE", "/cart/items/7", null, customer(1));

        assertEquals(200, response.statusCode());
        assertEquals(0, object(response).getAsJsonArray("items").size());
    }

    @Test
    void unknownBookIs404() throws Exception {
        HttpResponse<String> response = api.send("POST", "/cart/items",
                "{\"bookId\":99,\"quantity\":1}", customer(1));

        assertError(response, 404, "BOOK_NOT_FOUND");
    }

    @ParameterizedTest
    @ValueSource(strings = {"not json", "", "{}", "{\"bookId\":7}", "{\"bookId\":7,\"quantity\":0}",
            "{\"bookId\":-1,\"quantity\":1}"})
    void invalidItemIs400(String body) throws Exception {
        assertError(api.send("POST", "/cart/items", body, customer(1)), 400, "INVALID_INPUT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"quantity\":0}", "not json"})
    void invalidQuantityIs400(String body) throws Exception {
        addDune(2);

        assertError(api.send("PUT", "/cart/items/7", body, customer(1)), 400, "INVALID_INPUT");
    }

    @Test
    void catalogDownIs503() throws Exception {
        catalog.down = true;

        assertError(addDune(1), 503, "SERVICE_UNAVAILABLE");
    }

    @Test
    void missingIdentityIs401() throws Exception {
        assertError(api.send("GET", "/cart", null), 401, "UNAUTHORIZED");
    }

    @Test
    void nonNumericBookIdIs404() throws Exception {
        assertError(api.send("PUT", "/cart/items/abc", "{\"quantity\":1}", customer(1)), 404, "NOT_FOUND");
    }

    @Test
    void wrongMethodIs405() throws Exception {
        assertError(api.send("DELETE", "/cart", null, customer(1)), 405, "METHOD_NOT_ALLOWED");
    }

    @Test
    void correlationIdIsEchoed() throws Exception {
        HttpResponse<String> response = api.send("GET", "/cart", null,
                "X-User-Id", "1", "X-User-Role", "CUSTOMER", "X-Correlation-Id", "cid-7");

        assertEquals("cid-7", response.headers().firstValue("X-Correlation-Id").orElseThrow());
    }

    private HttpResponse<String> addDune(int quantity) throws Exception {
        return api.send("POST", "/cart/items", "{\"bookId\":7,\"quantity\":" + quantity + "}", customer(1));
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode());
        assertEquals(code, object(response).get("code").getAsString());
    }
}
