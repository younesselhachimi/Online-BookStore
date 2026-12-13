package com.bookstore.client.view;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

final class CoverDiskCache {
    private static final int SAVERS = 4;
    private static final CoverDiskCache SHARED = new CoverDiskCache(
            Path.of(System.getProperty("user.home"), ".online-bookstore", "covers"),
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build());

    private final Path directory;
    private final HttpClient http;
    private final Set<String> saving = ConcurrentHashMap.newKeySet();
    private final ExecutorService savers = Executors.newFixedThreadPool(SAVERS, task -> {
        Thread thread = new Thread(task, "bookstore-cover-saver");
        thread.setDaemon(true);
        return thread;
    });

    CoverDiskCache(Path directory, HttpClient http) {
        this.directory = directory;
        this.http = http;
    }

    static CoverDiskCache shared() {
        return SHARED;
    }

    String resolve(String location) {
        if (!isWeb(location))
            return location;
        Path file = fileFor(location);
        if (Files.isRegularFile(file))
            return file.toUri().toString();
        if (saving.add(location))
            savers.execute(() -> {
                try {
                    save(location, file);
                } finally {
                    saving.remove(location);
                }
            });
        return location;
    }

    Path fileFor(String location) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(location.getBytes(StandardCharsets.UTF_8));
            return directory.resolve(HexFormat.of().formatHex(digest) + ".img");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    boolean save(String location, Path file) {
        Path temporary = null;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(location)).timeout(Duration.ofSeconds(20)).GET().build();
            HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200 || !isRealImage(response.body()))
                return false;
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "cover", ".part");
            Files.write(temporary, response.body());
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            temporary = null;
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static boolean isRealImage(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length == 0)
            return false;
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        return image != null && image.getWidth() > 1 && image.getHeight() > 1;
    }

    private static boolean isWeb(String location) {
        return location != null && (location.startsWith("http://") || location.startsWith("https://"));
    }
}
