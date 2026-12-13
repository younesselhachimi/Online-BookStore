package com.bookstore.order.client;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import com.bookstore.order.model.OrderLine;

public class HttpInventoryClient implements InventoryClient {
    private record Item(long bookId, int quantity) { }
    private record ReservationRequest(long orderId, List<Item> items) { }

    private static final String RESERVATIONS = "/internal/reservations";
    private static final Set<String> STOCK_PROBLEMS = Set.of("OUT_OF_STOCK", "STOCK_NOT_FOUND");

    private final JsonHttp json;

    public HttpInventoryClient(HttpClient http, String baseUrl, Duration timeout) {
        this.json = new JsonHttp(http, baseUrl, timeout);
    }

    @Override
    public ReservationStatus reserve(long orderId, List<OrderLine> lines) {
        List<Item> items = lines.stream()
                .map(line -> new Item(line.getBookId(), line.getQuantity()))
                .toList();
        HttpResponse<String> response = json.post(RESERVATIONS, new ReservationRequest(orderId, items));
        if (response.statusCode() == 200)
            return ReservationStatus.RESERVED;
        if (STOCK_PROBLEMS.contains(json.errorCode(response)))
            return ReservationStatus.OUT_OF_STOCK;
        throw json.unexpected(response);
    }

    @Override
    public void confirm(long orderId) {
        json.requireOk(json.put(RESERVATIONS + "/" + orderId + "/confirm"));
    }

    @Override
    public void release(long orderId) {
        json.requireOk(json.put(RESERVATIONS + "/" + orderId + "/release"));
    }
}
