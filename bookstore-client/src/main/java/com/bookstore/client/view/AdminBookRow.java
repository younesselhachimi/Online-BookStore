package com.bookstore.client.view;

import com.bookstore.client.model.BookResponse;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

final class AdminBookRow extends ListCell<BookResponse> {
    private static final double COVER_W = 38;
    private static final double COVER_H = 54;

    private final StackPane cover = new StackPane();
    private final Label letter = new Label();
    private final ImageView picture = new ImageView();
    private final Label title = new Label();
    private final Label details = new Label();
    private final Label price = new Label();
    private final HBox row;

    AdminBookRow() {
        cover.getStyleClass().add("row-cover");
        cover.setMinSize(COVER_W, COVER_H);
        cover.setMaxSize(COVER_W, COVER_H);
        letter.getStyleClass().add("row-cover-letter");
        picture.setFitWidth(COVER_W);
        picture.setFitHeight(COVER_H);
        Rectangle clip = new Rectangle(COVER_W, COVER_H);
        clip.setArcWidth(6);
        clip.setArcHeight(6);
        picture.setClip(clip);
        cover.getChildren().addAll(letter, picture);

        title.getStyleClass().add("row-title");
        details.getStyleClass().add("row-details");
        price.getStyleClass().add("row-price");
        price.setMinWidth(StackPane.USE_PREF_SIZE);
        VBox text = new VBox(2, title, details);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);
        text.setMaxWidth(Double.MAX_VALUE);

        row = new HBox(12, cover, text, price);
        row.setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("admin-book-row");
    }

    @Override
    protected void updateItem(BookResponse book, boolean empty) {
        super.updateItem(book, empty);
        if (empty || book == null) {
            setGraphic(null);
            setText(null);
            return;
        }
        String name = book.title().strip();
        letter.setText(new String(Character.toChars(name.codePointAt(0))).toUpperCase());
        Image image = CoverView.thumbnail(book.coverReference());
        picture.imageProperty().unbind();
        picture.visibleProperty().unbind();
        picture.setImage(image);
        if (image == null)
            picture.setVisible(false);
        else
            picture.visibleProperty().bind(image.progressProperty().isEqualTo(1, 0.0001)
                    .and(image.errorProperty().not()));
        title.setText(book.title());
        details.setText(book.authorName() + "  ·  " + book.categoryName());
        price.setText(book.formattedPrice() + " MAD");
        setText(null);
        setGraphic(row);
    }
}
