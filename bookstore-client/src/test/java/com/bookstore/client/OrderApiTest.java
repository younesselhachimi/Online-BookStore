package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.OrderApi;
import com.bookstore.client.model.CartResponse;
import com.bookstore.client.model.OrderResponse;
import com.google.gson.JsonParser;

class OrderApiTest extends ClientHttpFixture {
    private static final String TOKEN = "T".repeat(43);
    private static final String CART = """
            {"customerId":1,"items":[{"bookId":7,"quantity":2},{"bookId":9,"quantity":1}]}
            """;
    private static final String CONFIRMED = """
            {"id":5,"customerId":1,"status":"CONFIRMED","totalInCentimes":2500,"paymentReference":"PAY-5",
             "lines":[{"bookId":7,"title":"Dune","unitPriceInCentimes":1250,"quantity":2}]}
            """;

    private OrderApi orders;

    @BeforeEach
    void createApi() {
        orders = new OrderApi(gateway);
    }

    @Test
    void cartIsReadWithToken() throws Exception {
        response = CART;

        CartResponse cart = orders.getCart(TOKEN);

        assertEquals("GET", receivedMethod);
        assertEquals("/cart", receivedPath);
        assertEquals("Bearer " + TOKEN, receivedToken);
        assertEquals(2, cart.items().size());
        assertEquals(7, cart.items().get(0).bookId());
        assertEquals(2, cart.items().get(0).quantity());
    }

    @Test
    void addToCartPostsBookAndQuantity() throws Exception {
        response = CART;

        orders.addToCart(7, 2, TOKEN);

        assertEquals("POST", receivedMethod);
        assertEquals("/cart/items", receivedPath);
        assertJson("{\"bookId\":7,\"quantity\":2}", receivedBody);
    }

    @Test
    void quantityIsUpdatedWithPut() throws Exception {
        response = CART;

        orders.updateQuantity(7, 5, TOKEN);

        assertEquals("PUT", receivedMethod);
        assertEquals("/cart/items/7", receivedPath);
        assertJson("{\"quantity\":5}", receivedBody);
    }

    @Test
    void itemIsRemovedWithDelete() throws Exception {
        response = "{\"customerId\":1,\"items\":[]}";

        CartResponse cart = orders.removeFromCart(7, TOKEN);

        assertEquals("DELETE", receivedMethod);
        assertEquals("/cart/items/7", receivedPath);
        assertEquals(0, cart.items().size());
    }

    @Test
    void checkoutReturnsTheOrder() throws Exception {
        status = 201;
        response = CONFIRMED;

        OrderResponse order = orders.checkout(TOKEN);

        assertEquals("POST", receivedMethod);
        assertEquals("/orders", receivedPath);
        assertEquals("CONFIRMED", order.status());
        assertEquals("PAY-5", order.paymentReference());
        assertEquals(2500, order.lines().get(0).totalInCentimes());
    }

    @Test
    void uncertainCheckoutIsReturnedAsIs() throws Exception {
        status = 202;
        response = CONFIRMED.replace("\"CONFIRMED\"", "\"OUTCOME_UNKNOWN\"").replace(",\"paymentReference\":\"PAY-5\"", "");

        OrderResponse order = orders.checkout(TOKEN);

        assertEquals("OUTCOME_UNKNOWN", order.status());
        assertNull(order.paymentReference());
    }

    @Test
    void failedCheckoutKeepsTheReason() throws Exception {
        status = 201;
        response = CONFIRMED.replace("\"CONFIRMED\"", "\"FAILED\"")
                .replace("\"paymentReference\":\"PAY-5\"", "\"failureReason\":\"Not enough stock.\"");

        assertEquals("Not enough stock.", orders.checkout(TOKEN).failureReason());
    }

    @Test
    void historyAndOneOrderUseOrderRoutes() throws Exception {
        response = "[" + CONFIRMED + "]";
        List<OrderResponse> history = orders.history(TOKEN);
        assertEquals("/orders", receivedPath);
        assertEquals(1, history.size());

        response = CONFIRMED;
        assertEquals(5, orders.findOrder(5, TOKEN).id());
        assertEquals("/orders/5", receivedPath);
    }

    @Test
    void allOrdersUseTheAdminRoute() throws Exception {
        response = "[" + CONFIRMED + "," + CONFIRMED.replace("\"id\":5", "\"id\":6") + "]";

        List<OrderResponse> all = orders.allOrders(TOKEN);

        assertEquals("/admin/orders", receivedPath);
        assertEquals(2, all.size());
    }

    @Test
    void errorCodeIsKept() {
        status = 409;
        response = "{\"code\":\"CHECKOUT_IN_PROGRESS\",\"message\":\"x\",\"correlationId\":\"c-1\"}";

        GatewayException error = assertThrows(GatewayException.class, () -> orders.checkout(TOKEN));

        assertEquals(409, error.getStatusCode());
        assertEquals("CHECKOUT_IN_PROGRESS", error.getCode());
    }

    @Test
    void invalidAnswerIsRejected() {
        response = CONFIRMED.replace("\"CONFIRMED\"", "\"MAYBE\"");

        assertThrows(IOException.class, () -> orders.checkout(TOKEN));
    }

    @Test
    void invalidArgumentsAreRejectedBeforeSending() {
        assertRejected(() -> orders.getCart(null));
        assertRejected(() -> orders.addToCart(0, 1, TOKEN));
        assertRejected(() -> orders.addToCart(7, 0, TOKEN));
        assertRejected(() -> orders.updateQuantity(7, -1, TOKEN));
        assertRejected(() -> orders.removeFromCart(-7, TOKEN));
        assertRejected(() -> orders.findOrder(0, TOKEN));
        assertRejected(() -> orders.allOrders(" "));
        assertNull(receivedMethod);
    }

    private static void assertRejected(Executable call) {
        assertThrows(IllegalArgumentException.class, call);
    }

    private static void assertJson(String expected, String actual) {
        assertEquals(JsonParser.parseString(expected), JsonParser.parseString(actual));
    }
}
