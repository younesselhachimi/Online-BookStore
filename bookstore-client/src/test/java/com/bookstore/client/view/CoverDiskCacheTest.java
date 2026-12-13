package com.bookstore.client.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class CoverDiskCacheTest {
    @TempDir
    Path directory;

    private HttpServer server;
    private String baseUrl;
    private CoverDiskCache cache;

    @BeforeEach
    void start() throws IOException {
        byte[] cover = png(12, 18);
        byte[] dot = png(1, 1);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/cover.png", exchange -> reply(exchange, 200, cover));
        server.createContext("/dot.png", exchange -> reply(exchange, 200, dot));
        server.createContext("/text", exchange -> reply(exchange, 200, "not an image".getBytes(StandardCharsets.UTF_8)));
        server.createContext("/missing.png", exchange -> reply(exchange, 404, cover));
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        cache = new CoverDiskCache(directory, HttpClient.newHttpClient());
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void savedCoverIsServedFromDisk() {
        String location = baseUrl + "/cover.png";
        Path file = cache.fileFor(location);

        assertTrue(cache.save(location, file));

        assertTrue(Files.isRegularFile(file));
        assertEquals(file.toUri().toString(), cache.resolve(location));
    }

    @Test
    void unsavedCoverIsLoadedFromTheWebAndSavedInTheBackground() throws Exception {
        String location = baseUrl + "/cover.png";

        assertEquals(location, cache.resolve(location));

        Path file = cache.fileFor(location);
        for (int i = 0; i < 50 && !Files.exists(file); i++)
            Thread.sleep(100);
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void brokenAnswersAreNeverSaved() throws IOException {
        for (String path : new String[] {"/missing.png", "/text", "/dot.png", "/nothing-here"}) {
            String location = baseUrl + path;
            assertFalse(cache.save(location, cache.fileFor(location)), path);
        }
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void localCoversAreLeftAsTheyAre() {
        assertEquals("jar:file:/app.jar!/covers/a.jpg", cache.resolve("jar:file:/app.jar!/covers/a.jpg"));
    }

    @Test
    void eachAddressHasItsOwnFile() {
        assertNotEquals(cache.fileFor(baseUrl + "/a.png"), cache.fileFor(baseUrl + "/b.png"));
        assertEquals(cache.fileFor(baseUrl + "/a.png"), cache.fileFor(baseUrl + "/a.png"));
    }

    private static void reply(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static byte[] png(int width, int height) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return bytes.toByteArray();
    }
}
