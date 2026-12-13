package com.bookstore.client.view;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.text.TextAlignment;
import java.net.URI;
import java.net.URL;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CoverView extends StackPane {
    private static final int CACHE_SIZE = 200;
    private static final Map<String, Image> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private final ImageView picture = new ImageView();
    private final Label fallback = new Label();
    private final ChangeListener<Number> onProgress = (observable, before, after) -> showCurrent();
    private final ChangeListener<Boolean> onError = (observable, before, after) -> showCurrent();
    private Image current;

    public CoverView() {
        this(240, 340);
    }

    public CoverView(double width, double height) {
        picture.setFitWidth(width);
        picture.setFitHeight(height);
        picture.setPreserveRatio(true);
        fallback.setWrapText(true);
        fallback.setMaxWidth(width);
        fallback.setAlignment(Pos.CENTER);
        fallback.setTextAlignment(TextAlignment.CENTER);
        fallback.getStyleClass().add("cover-hint");
        setAlignment(Pos.CENTER);
        setMinSize(width + 20, height + 20);
        setPrefSize(width + 20, height + 20);
        setMaxSize(width + 20, height + 20);
        getChildren().addAll(picture, fallback);
        clear();
    }

    public void showHint(String message) {
        cancelCurrent();
        showFallback(message);
    }

    public void clear() {
        cancelCurrent();
        showFallback("Select a book to see its cover.");
    }

    public void setReference(String reference) {
        cancelCurrent();
        if (reference == null || reference.isBlank()) {
            showFallback("No cover available.");
            return;
        }
        showFallback("Loading cover…");
        try {
            String location = resolveLocation(reference.strip());
            if (location == null) {
                showFallback("No cover available.");
                return;
            }
            Image image = cached(location);
            current = image;
            image.progressProperty().addListener(onProgress);
            image.errorProperty().addListener(onError);
            updateImage(image);
        } catch (IllegalArgumentException exception) {
            showFallback("Cover could not be loaded.");
        }
    }

    static String resolveLocation(String reference) {
        URI uri = URI.create(reference);
        if (uri.isAbsolute()) {
            boolean web = "http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme());
            if (!web || uri.getHost() == null || uri.getRawUserInfo() != null) return null;
            return uri.toASCIIString();
        }
        if (uri.getRawAuthority() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) return null;
        String path = reference.startsWith("/") ? reference : "/" + reference;
        URL resource = CoverView.class.getResource(path);
        return resource == null ? null : resource.toExternalForm();
    }

    private void updateImage(Image image) {
        if (current != image) return; // A previously selected cover must not replace the current one.
        if (image.isError()) {
            showFallback("Cover could not be loaded.");
        } else if (image.getProgress() >= 1) {
            if (image.getWidth() <= 0 || image.getHeight() <= 0) {
                showFallback("Cover could not be loaded.");
                return;
            }
            picture.setImage(image);
            picture.setVisible(true);
            fallback.setVisible(false);
        }
    }

    public static void preload(Collection<String> references) {
        for (String reference : references) {
            if (reference == null || reference.isBlank()) continue;
            try {
                String location = resolveLocation(reference.strip());
                if (location != null) cached(location);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    /** A cached cover image for small thumbnails, or null when there is no usable reference. */
    static Image thumbnail(String reference) {
        if (reference == null || reference.isBlank()) return null;
        try {
            String location = resolveLocation(reference.strip());
            return location == null ? null : cached(location);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static Image cached(String location) {
        Image image = CACHE.get(location);
        if (image == null || image.isError()) {
            image = new Image(CoverDiskCache.shared().resolve(location), true);
            CACHE.put(location, image);
        }
        return image;
    }

    private void showCurrent() {
        if (current != null) updateImage(current);
    }

    private void cancelCurrent() {
        if (current != null) {
            current.progressProperty().removeListener(onProgress);
            current.errorProperty().removeListener(onError);
            current = null;
        }
        picture.setImage(null);
    }

    private void showFallback(String message) {
        picture.setImage(null);
        picture.setVisible(false);
        fallback.setText(message);
        fallback.setVisible(true);
    }
}
