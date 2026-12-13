package com.bookstore.order;

import java.time.Duration;
import java.util.Map;

public record OrderConfig(int port, String catalogUrl, String inventoryUrl, String paymentUrl,
                          long refuseAboveInCentimes, Duration timeout) {

    public OrderConfig {
        if (port < 0 || port > 65535)
            throw new IllegalArgumentException("Port must be between 0 and 65535.");
        if (catalogUrl == null || catalogUrl.isBlank() || inventoryUrl == null || inventoryUrl.isBlank())
            throw new IllegalArgumentException("Catalog and Inventory URLs are required.");
        if (paymentUrl != null && paymentUrl.isBlank())
            throw new IllegalArgumentException("Payment URL cannot be blank.");
        if (refuseAboveInCentimes < 0)
            throw new IllegalArgumentException("The payment refusal limit cannot be negative.");
        if (timeout == null || timeout.isZero() || timeout.isNegative())
            throw new IllegalArgumentException("Timeout must be positive.");
    }

    public static OrderConfig fromEnvironment(Map<String, String> env) {
        return new OrderConfig(
                Integer.parseInt(env.getOrDefault("ORDER_PORT", "8084")),
                env.getOrDefault("CATALOG_URL", "http://localhost:8081"),
                env.getOrDefault("INVENTORY_URL", "http://localhost:8082"),
                env.get("PAYMENT_URL"),
                Long.parseLong(env.getOrDefault("PAYMENT_REFUSE_ABOVE_CENTIMES", "1000000")),
                Duration.ofMillis(Long.parseLong(env.getOrDefault("REMOTE_TIMEOUT_MS", "2000"))));
    }

    public static String required(Map<String, String> env, String key) {
        String value = env.get(key);
        if (value == null || value.isBlank())
            throw new IllegalArgumentException(key + " must be set.");
        return value;
    }
}
