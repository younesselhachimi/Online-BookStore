package com.bookstore.order.api;

import static com.bookstore.order.api.ApiServer.admin;
import static com.bookstore.order.api.ApiServer.array;
import static com.bookstore.order.api.ApiServer.customer;
import static com.bookstore.order.api.ApiServer.object;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.model.Cart;
import com.bookstore.order.service.CheckoutService;
import com.bookstore.order.service.FakeCatalogClient;
import com.bookstore.order.service.FakeInventoryClient;
import com.bookstore.order.service.FakePaymentClient;
import com.bookstore.order.service.InMemoryCartRepository;
import com.bookstore.order.service.InMemoryOrderRepository;
import com.bookstore.order.service.OrderQueryService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

class OrderHandlerTest {
    private final InMemoryCartRepository carts = new InMemoryCartRepository();
    private final InMemoryOrderRepository orders = new InMemoryOrderRepository();
    private final FakeCatalogClient catalog = new FakeCatalogClient();
    private final FakeInventoryClient inventory = new FakeInventoryClient();
    private final FakePaymentClient payment = new FakePaymentClient();
    private ApiServer api;

    @BeforeEach
    void start() {
        catalog.addBook(7, "Dune", 1250);
        CheckoutService checkout = new CheckoutService(carts, orders, catalog, inventory, payment);
        OrderHandler handler = new OrderHandler(checkout, new OrderQueryService(orders), new Gson());
        api = ApiServer.start(Map.of("/orders", handler, "/admin/orders", handler));
    }

    @AfterEach
    void stop() {
        api.close();
    }

    @Test
    void checkoutCreatesConfirmedOrder() throws Exception {
        HttpResponse<String> response = checkout(1);

        assertEquals(201, response.statusCode());
        assertEquals("/orders/1", response.headers().firstValue("Location").orElseThrow());
        JsonObject order = object(response);
        assertEquals("CONFIRMED", order.get("status").getAsString());
        assertEquals(2500, order.get("totalInCentimes").getAsLong());
        assertEquals("PAY-1", order.get("paymentReference").getAsString());
        JsonObject line = order.getAsJsonArray("lines").get(0).getAsJsonObject();
        assertEquals("Dune", line.get("title").getAsString());
        assertEquals(2, line.get("quantity").getAsInt());
    }

    @Test
    void outOfStockIsFailedOrder() throws Exception {
        inventory.nextStatus = ReservationStatus.OUT_OF_STOCK;

        HttpResponse<String> response = checkout(1);

        assertEquals(201, response.statusCode());
        assertEquals("FAILED", object(response).get("status").getAsString());
        assertEquals("Not enough stock.", object(response).get("failureReason").getAsString());
        assertEquals("OUT_OF_STOCK", object(response).get("failureCode").getAsString());
    }

    @Test
    void uncertainCheckoutIs202() throws Exception {
        inventory.nextStatus = ReservationStatus.UNKNOWN;

        HttpResponse<String> response = checkout(1);

        assertEquals(202, response.statusCode());
        assertEquals("OUTCOME_UNKNOWN", object(response).get("status").getAsString());
    }

    @Test
    void emptyCartIs409() throws Exception {
        assertError(api.send("POST", "/orders", null, customer(1)), 409, "EMPTY_CART");
    }

    @Test
    void unresolvedOrderIs409() throws Exception {
        inventory.nextStatus = ReservationStatus.UNKNOWN;
        checkout(1);

        assertError(checkout(1), 409, "CHECKOUT_IN_PROGRESS");
    }

    @Test
    void catalogDownIs503() throws Exception {
        catalog.down = true;

        assertError(checkout(1), 503, "SERVICE_UNAVAILABLE");
    }

    @Test
    void historyShowsOnlyOwnOrders() throws Exception {
        checkout(1);
        checkout(2);

        HttpResponse<String> response = api.send("GET", "/orders", null, customer(1));

        assertEquals(200, response.statusCode());
        assertEquals(1, array(response).size());
        assertEquals(1, array(response).get(0).getAsJsonObject().get("customerId").getAsLong());
    }

    @Test
    void customerSeesOwnOrder() throws Exception {
        checkout(1);

        HttpResponse<String> response = api.send("GET", "/orders/1", null, customer(1));

        assertEquals(200, response.statusCode());
        assertEquals(1, object(response).get("id").getAsLong());
    }

    @Test
    void otherCustomersOrderIs404() throws Exception {
        checkout(1);

        assertError(api.send("GET", "/orders/1", null, customer(2)), 404, "ORDER_NOT_FOUND");
    }

    @Test
    void adminSeesAnyOrder() throws Exception {
        checkout(1);

        assertEquals(200, api.send("GET", "/orders/1", null, admin(99)).statusCode());
    }

    @Test
    void adminListsAllOrders() throws Exception {
        checkout(1);
        checkout(2);

        HttpResponse<String> response = api.send("GET", "/admin/orders", null, admin(99));

        assertEquals(200, response.statusCode());
        assertEquals(2, array(response).size());
    }

    @Test
    void customerCannotListAllOrders() throws Exception {
        assertError(api.send("GET", "/admin/orders", null, customer(1)), 403, "FORBIDDEN");
    }

    @ParameterizedTest
    @CsvSource({"'', CUSTOMER", "abc, CUSTOMER", "0, CUSTOMER", "1, GUEST", "1, ''"})
    void invalidIdentityIs401(String userId, String role) throws Exception {
        HttpResponse<String> response = api.send("GET", "/orders", null,
                "X-User-Id", userId, "X-User-Role", role);

        assertError(response, 401, "UNAUTHORIZED");
    }

    @Test
    void nonNumericOrderIdIs404() throws Exception {
        assertError(api.send("GET", "/orders/abc", null, customer(1)), 404, "NOT_FOUND");
    }

    @Test
    void wrongMethodIs405() throws Exception {
        assertError(api.send("DELETE", "/orders", null, customer(1)), 405, "METHOD_NOT_ALLOWED");
    }

    private HttpResponse<String> checkout(long customerId) throws Exception {
        Cart cart = new Cart(customerId);
        cart.addItem(7, 2);
        carts.save(cart);
        return api.send("POST", "/orders", null, customer(customerId));
    }

    private static void assertError(HttpResponse<String> response, int status, String code) {
        assertEquals(status, response.statusCode());
        assertEquals(code, object(response).get("code").getAsString());
    }
}
