package com.bookstore.client.view;

import com.bookstore.client.model.BookResponse;
import javafx.animation.ScaleTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/** One book in the catalogue grid: cover, title, author, category and price. */
final class BookCard extends VBox {
    static final double WIDTH = 180;
    static final double HEIGHT = 365;   // Room for the "Details" link above the price row.
    private static final double COVER_W = 140;
    private static final double COVER_H = 200;

    private final BookResponse book;

    /**
     * @param onAdd     action of the card's "Add to cart" button, or null for no button.
     * @param onDetails action of the card's "Details" link.
     */
    BookCard(BookResponse book, Runnable onAdd, Runnable onDetails) {
        super(4);
        this.book = book;
        getStyleClass().add("book-card");
        setAlignment(Pos.TOP_LEFT);
        setPrefWidth(WIDTH);
        setMaxWidth(WIDTH);
        setPrefHeight(HEIGHT);           // Equal heights keep the grid rows aligned.
        setMinHeight(HEIGHT);

        Label category = new Label(book.categoryName().toUpperCase());
        category.getStyleClass().add("card-category");
        Label title = new Label(book.title());
        title.getStyleClass().add("book-title");
        title.setWrapText(true);
        title.setMaxHeight(40);          // At most two lines.
        Label author = new Label(book.authorName());
        author.getStyleClass().add("book-author");
        Button details = new Button("Details");
        details.getStyleClass().add("card-details");
        details.setFocusTraversable(false); // Same reason as the Add button below.
        details.setOnAction(event -> onDetails.run());

        Label price = new Label(book.formattedPrice() + " MAD");
        price.getStyleClass().add("price-tag");
        Region push = new Region();
        HBox.setHgrow(push, Priority.ALWAYS);
        HBox bottom = new HBox(6, price, push);
        bottom.setAlignment(Pos.CENTER_LEFT);
        if (onAdd != null) {
            Button add = new Button("Add");
            add.getStyleClass().add("card-add");
            // Not a focus target: focusing it would make the page scroll to it (on click, or when
            // focus leaves a field disabled during loading), moving the button away from the mouse.
            add.setFocusTraversable(false);
            add.setMinWidth(Region.USE_PREF_SIZE);   // Never shrink to "..." next to a long price.
            add.setOnAction(event -> onAdd.run());
            bottom.getChildren().add(add);
        }
        Region fill = new Region();      // Pushes the price row to the bottom of the card.
        VBox.setVgrow(fill, Priority.ALWAYS);

        StackPane coverBox = cover();
        VBox.setMargin(coverBox, new Insets(0, 0, 4, 0));
        setFillWidth(true);
        HBox coverRow = new HBox(coverBox);
        coverRow.setAlignment(Pos.CENTER);

        getChildren().addAll(coverRow, category, title, author, details, fill, bottom);
        Tooltip.install(this, new Tooltip(book.title() + "\n" + book.authorName()));

        // Hover: grow slightly; the stylesheet adds a deeper shadow.
        ScaleTransition grow = new ScaleTransition(Duration.millis(120), this);
        setOnMouseEntered(event -> animate(grow, 1.03));
        setOnMouseExited(event -> animate(grow, 1));
    }

    BookResponse book() { return book; }

    void setSelected(boolean selected) {
        if (!selected) getStyleClass().remove("selected");
        else if (!getStyleClass().contains("selected")) getStyleClass().add("selected");
    }

    private static void animate(ScaleTransition transition, double scale) {
        transition.stop();
        transition.setToX(scale);
        transition.setToY(scale);
        transition.playFromStart();
    }

    private StackPane cover() {
        StackPane frame = new StackPane();
        frame.getStyleClass().add("cover-frame");
        frame.setMinSize(COVER_W, COVER_H);
        frame.setMaxSize(COVER_W, COVER_H);

        // Letter on a gradient: only for books without a usable cover.
        String title = book.title().strip();
        Label letter = new Label(new String(Character.toChars(title.codePointAt(0))).toUpperCase());
        letter.getStyleClass().add("cover-placeholder");
        frame.getChildren().add(letter);

        Image image = CoverView.thumbnail(book.coverReference());
        if (image != null) {
            // Neutral grey while the cover downloads, so loading never looks like a missing image.
            Region loading = new Region();
            loading.getStyleClass().add("cover-loading");
            loading.setMaxSize(COVER_W, COVER_H);
            loading.visibleProperty().bind(image.progressProperty().lessThan(1)
                    .and(image.errorProperty().not()));

            ImageView view = new ImageView(image);
            view.setFitWidth(COVER_W);
            view.setFitHeight(COVER_H);
            Rectangle clip = new Rectangle(COVER_W, COVER_H); // Rounded corners.
            clip.setArcWidth(16);
            clip.setArcHeight(16);
            view.setClip(clip);
            view.visibleProperty().bind(image.progressProperty().isEqualTo(1, 0.0001)
                    .and(image.errorProperty().not()));
            letter.visibleProperty().bind(image.errorProperty()); // Letter only if the download failed.
            frame.getChildren().addAll(loading, view);
        }
        return frame;
    }
}
