package com.bookstore.inventory.api;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import com.bookstore.inventory.service.InventoryService;
import com.google.gson.Gson;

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

    private void getStock(HttpExchange ex, String cid, String[] parts) throws IOException { }
    private void updateStock(HttpExchange ex, String cid, String[] parts) throws IOException { }
    private void reserve(HttpExchange ex, String cid) throws IOException { }
    private void confirm(HttpExchange ex, String cid, String[] parts) throws IOException { }
    private void release(HttpExchange ex, String cid, String[] parts) throws IOException { }
    private void sendError(HttpExchange ex, RuntimeException e, String cid) throws IOException { }
}

