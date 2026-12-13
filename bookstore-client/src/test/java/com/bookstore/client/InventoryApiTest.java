package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.api.InventoryApi;
import com.bookstore.client.model.StockResponse;
import com.google.gson.JsonParser;

class InventoryApiTest extends ClientHttpFixture {
    private static final String TOKEN = "T".repeat(43);

    private InventoryApi inventory;

    @BeforeEach
    void createApi() {
        inventory = new InventoryApi(gateway);
    }

    @Test
    void stockIsReadThroughTheAdminRoute() throws Exception {
        response = "{\"bookId\":7,\"onHand\":10,\"available\":8}";

        StockResponse stock = inventory.getStock(7, TOKEN);

        assertEquals("GET", receivedMethod);
        assertEquals("/admin/stock/7", receivedPath);
        assertEquals("Bearer " + TOKEN, receivedToken);
        assertEquals(10, stock.onHand());
        assertEquals(8, stock.available());
    }

    @Test
    void stockIsUpdatedWithPut() throws Exception {
        response = "{\"bookId\":7,\"onHand\":12,\"available\":10}";

        StockResponse stock = inventory.updateStock(7, 12, TOKEN);

        assertEquals("PUT", receivedMethod);
        assertEquals("/admin/stock/7", receivedPath);
        assertEquals(JsonParser.parseString("{\"onHand\":12}"), JsonParser.parseString(receivedBody));
        assertEquals(12, stock.onHand());
    }

    @Test
    void missingStockKeepsItsCode() {
        status = 404;
        response = "{\"code\":\"STOCK_NOT_FOUND\",\"message\":\"x\",\"correlationId\":\"c-1\"}";

        GatewayException error = assertThrows(GatewayException.class, () -> inventory.getStock(7, TOKEN));

        assertEquals("STOCK_NOT_FOUND", error.getCode());
    }

    @Test
    void rejectedUpdateKeepsItsCode() {
        status = 400;
        response = "{\"code\":\"INVALID_INPUT\",\"message\":\"x\",\"correlationId\":\"c-1\"}";

        GatewayException error = assertThrows(GatewayException.class, () -> inventory.updateStock(7, 1, TOKEN));

        assertEquals(400, error.getStatusCode());
    }

    @Test
    void impossibleStockAnswerIsRejected() {
        response = "{\"bookId\":7,\"onHand\":2,\"available\":5}";

        assertThrows(IOException.class, () -> inventory.getStock(7, TOKEN));
    }

    @Test
    void invalidArgumentsAreRejectedBeforeSending() {
        assertThrows(IllegalArgumentException.class, () -> inventory.getStock(0, TOKEN));
        assertThrows(IllegalArgumentException.class, () -> inventory.updateStock(7, -1, TOKEN));
        assertThrows(IllegalArgumentException.class, () -> inventory.updateStock(7, 3, null));
        assertNull(receivedMethod);
    }
}
