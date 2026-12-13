package com.bookstore.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OrderConfigTest {

    @Test
    void defaultsAreUsedWhenUnset() {
        OrderConfig config = OrderConfig.fromEnvironment(Map.of());

        assertEquals(8084, config.port());
        assertEquals("http://localhost:8081", config.catalogUrl());
        assertEquals("http://localhost:8082", config.inventoryUrl());
        assertNull(config.paymentUrl());
        assertEquals(1_000_000, config.refuseAboveInCentimes());
        assertEquals(Duration.ofSeconds(2), config.timeout());
    }

    @Test
    void environmentIsRead() {
        OrderConfig config = OrderConfig.fromEnvironment(Map.of(
                "ORDER_PORT", "9000",
                "CATALOG_URL", "http://catalog:8081",
                "INVENTORY_URL", "http://inventory:8082",
                "PAYMENT_URL", "http://payment:9999",
                "PAYMENT_REFUSE_ABOVE_CENTIMES", "5000",
                "REMOTE_TIMEOUT_MS", "750"));

        assertEquals(9000, config.port());
        assertEquals("http://catalog:8081", config.catalogUrl());
        assertEquals("http://inventory:8082", config.inventoryUrl());
        assertEquals("http://payment:9999", config.paymentUrl());
        assertEquals(5000, config.refuseAboveInCentimes());
        assertEquals(Duration.ofMillis(750), config.timeout());
    }

    @ParameterizedTest
    @CsvSource({"ORDER_PORT, abc", "ORDER_PORT, 70000", "REMOTE_TIMEOUT_MS, 0",
            "PAYMENT_REFUSE_ABOVE_CENTIMES, -1", "CATALOG_URL, ' '", "PAYMENT_URL, ' '"})
    void invalidValueIsRejected(String key, String value) {
        assertThrows(IllegalArgumentException.class, () -> OrderConfig.fromEnvironment(Map.of(key, value)));
    }

    @Test
    void missingRequiredValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> OrderConfig.required(Map.of(), "DB_URL"));
        assertEquals("jdbc:x", OrderConfig.required(Map.of("DB_URL", "jdbc:x"), "DB_URL"));
    }
}
