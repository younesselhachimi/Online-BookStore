package com.bookstore.client.view;

import javafx.scene.control.Label;

public final class Headings {
    private Headings() {
    }

    public static Label title(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("title");
        return label;
    }
}
