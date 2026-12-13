package com.bookstore.client.view;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import java.net.URI;
import java.net.URL;

public final class CoverView extends StackPane {
    private final ImageView picture = new ImageView();
    private final Label fallback = new Label();
    private Image current;

    public CoverView() {
        picture.setFitWidth(150);
        picture.setFitHeight(210);
        picture.setPreserveRatio(true);
        fallback.setWrapText(true);
        fallback.setMaxWidth(150);
        fallback.setAlignment(Pos.CENTER);
        setAlignment(Pos.CENTER);
        setMinSize(170, 230);
        setPrefSize(170, 230);
        getChildren().addAll(picture, fallback);
        clear();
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
            Image image = new Image(location, true);
            current = image;
            image.progressProperty().addListener((observable, previous, progress) -> updateImage(image));
            image.errorProperty().addListener((observable, previous, failed) -> updateImage(image));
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

    private void cancelCurrent() {
        if (current != null) {
            current.cancel();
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
