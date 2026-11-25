package com.bookstore.inventory.api;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.ForbiddenException;
import com.bookstore.inventory.exception.InvalidTransitionException;
import com.bookstore.inventory.exception.OutOfStockException;
import com.bookstore.inventory.exception.ReservationNotFoundException;
import com.bookstore.inventory.exception.StockNotFoundException;
import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;
import com.bookstore.inventory.service.InventoryService;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;

 public class InventoryHandler implements HttpHandler {
    private final InventoryService service;
    private final Gson gson;

    public InventoryHandler(InventoryService service, Gson gson) {
        this.service = service;
        this.gson = gson;
    }

    @Override
    public void handle(HttpExchange ex) throws IOException { 
        String cid = ex.getRequestHeaders().getFirst("X-Correlation-Id");
        if (cid == null) cid = UUID.randomUUID().toString();

        try {
            String methode = ex.getRequestMethod();
            String[] parts = ex.getRequestURI().getPath().split("/");

            if (methode.equals("GET")  && isStock(parts))                 
                getStock(ex, cid, parts);
            else if (methode.equals("PUT")  && isStock(parts))                 
                updateStock(ex, cid, parts);
            else if (methode.equals("POST") && parts.length == 3 && isRes(parts))  
                reserve(ex, cid);
            else if (methode.equals("PUT")  && isAction(parts, "confirm"))     
                confirm(ex, cid, parts);
            else if (methode.equals("PUT")  && isAction(parts, "release"))     
                release(ex, cid, parts);
            else sendJson(ex, 404, new ErrorResponse("NOT_FOUND", "No such route", cid), cid);

        } catch (RuntimeException e) {
            sendError(ex, e, cid);      // step 5
        }
    }

    // /admin/stock/{id}
    private boolean isStock(String[] p) {
        return p.length == 4 && p[1].equals("admin") && p[2].equals("stock");
    }

    // starts with /internal/reservations
    private boolean isRes(String[] p) {
        return p.length >= 3 && p[1].equals("internal") && p[2].equals("reservations");
    }

    // /internal/reservations/{id}/{action}
    private boolean isAction(String[] p, String action) {
        return p.length == 5 && isRes(p) && p[4].equals(action);
    }

    private <T> T readJson(HttpExchange ex, Class<T> type) throws IOException {
        try (Reader r = new InputStreamReader(ex.getRequestBody(), StandardCharsets.UTF_8)) {
            return gson.fromJson(r, type);
        }
    }

    private void sendJson(HttpExchange ex, int status, Object body, String correlationId) throws IOException {
        byte[] bytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.getResponseHeaders().set("X-Correlation-Id", correlationId);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private void getStock(HttpExchange ex, String cid, String[] parts) throws IOException {
        requireAdmin(ex);

        long bookId = Long.parseLong(parts[parts.length-1]);
        StockItem item = service.getStock(bookId);
        sendJson(ex, 200, new StockResponse(bookId, item.getOnHand(), item.available()), cid);
    }
    private void updateStock(HttpExchange ex, String cid, String[] parts) throws IOException {
        requireAdmin(ex);

        long bookId = Long.parseLong(parts[parts.length-1]);
        StockUpdateRequest req = readJson(ex, StockUpdateRequest.class);

        if (req == null || req.onHand() == null)
            throw new IllegalArgumentException("onHand is required.");

        StockItem item = service.updateStock(bookId, req.onHand());
        sendJson(ex, 200, new StockResponse(bookId, item.getOnHand(), item.available()), cid);
    }
    private void reserve(HttpExchange ex, String cid) throws IOException {
        ReservationRequest req = readJson(ex, ReservationRequest.class);

        if (req == null || req.items() == null) 
            throw new IllegalArgumentException("orderId and items are required.");

        List<StockRequest> lines = new ArrayList<>();
        for (ReservationRequest.Item item : req.items()) {
            if (item == null)
                throw new IllegalArgumentException("Item cannot be null.");

            StockRequest line = new StockRequest(item.bookId(), item.quantity());
            lines.add(line);
        }

        Reservation r = service.reserve(req.orderId(), lines);
        sendJson(ex, 200, new ReservationResponse(r.getOrderId(), r.getStatus()), cid);
    }
    private void confirm(HttpExchange ex, String cid, String[] parts) throws IOException {
        long orderId = Long.parseLong(parts[parts.length-2]);
        Reservation r = service.confirmReservation(orderId);
        sendJson(ex, 200, new ReservationResponse(r.getOrderId(), r.getStatus()), cid);
    }
    private void release(HttpExchange ex, String cid, String[] parts) throws IOException {
        long orderId = Long.parseLong(parts[parts.length-2]);
        Reservation r = service.releaseReservation(orderId);
        sendJson(ex, 200, new ReservationResponse(r.getOrderId(), r.getStatus()), cid);
    }
    private void sendError(HttpExchange ex, RuntimeException e, String cid) throws IOException {
        int status; String code;

        if (e instanceof ReservationNotFoundException) {
            status = 404; code = "RESERVATION_NOT_FOUND";
        } else if (e instanceof StockNotFoundException) {
            status = 404; code = "STOCK_NOT_FOUND"; 
        } else if (e instanceof OutOfStockException) {
            status = 409 ; code = "OUT_OF_STOCK";
        } else if (e instanceof InvalidTransitionException) {
            status = 409; code = "CONFLICT";
        } else if (e instanceof ForbiddenException) {
            status = 403; code = "FORBIDDEN";
        } else if (e instanceof DuplicateReservationException) {
            status = 409; code = "DUPLICATE_ID";
        } else if (e instanceof IllegalArgumentException || e instanceof JsonParseException) {
            status = 400; code = "INVALID_INPUT";
        } else {
            status = 503; code = "SERVICE_UNAVAILABLE";
        }

        sendJson(ex, status, new ErrorResponse(code, e.getMessage(), cid), cid);
    }

    private void requireAdmin(HttpExchange ex) {
        String role = ex.getRequestHeaders().getFirst("X-User-Role");
        if (!"ADMIN".equals(role))
            throw new ForbiddenException("Admin role required.");
    }
}