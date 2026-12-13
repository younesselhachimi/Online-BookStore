package com.bookstore.client.view;

import com.bookstore.client.model.*;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import java.util.List;
import java.util.Optional;
import java.time.format.DateTimeParseException;

/** Small modal forms; HTTP operations stay in the screen controller. */
public final class AdminLookupDialogs {
    private AdminLookupDialogs() { }

    public static Optional<AuthorInput> author(Window owner) {
        TextField name = new TextField();
        DatePicker birthDate = new DatePicker();
        birthDate.setEditable(false);
        TextField nationality = new TextField();
        Label error = new Label();
        error.setWrapText(true);
        Dialog<AuthorInput> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Add author");
        dialog.getDialogPane().setContent(new VBox(8, new Label("Name"), name,
                new Label("Birth date (optional)"), birthDate, new Label("Nationality (optional)"), nationality, error));
        ButtonType save = new ButtonType("Continue", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        dialog.getDialogPane().lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try { input(name, birthDate, nationality); }
            catch (IllegalArgumentException | DateTimeParseException exception) {
                error.setText(exception.getMessage());
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == save ? input(name, birthDate, nationality) : null);
        return dialog.showAndWait();
    }

    private static AuthorInput input(TextField name, DatePicker date, TextField nationality) {
        return new AuthorInput(name.getText(), date.getValue() == null ? null : date.getValue().toString(),
                nationality.getText(), false);
    }

    public static Optional<String> category(Window owner) {
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(owner);
        dialog.setTitle("Add category");
        dialog.setHeaderText("Enter a category name");
        return dialog.showAndWait();
    }

    public static Optional<AuthorChoice> chooseAuthor(Window owner, List<AuthorResponse> matches, boolean allowDifferent) {
        List<AuthorChoice> choices = new java.util.ArrayList<>();
        for (AuthorResponse author : matches) choices.add(new AuthorChoice(author));
        if (allowDifferent) choices.add(new AuthorChoice(null));
        ChoiceDialog<AuthorChoice> dialog = new ChoiceDialog<>(choices.get(0), choices);
        dialog.initOwner(owner);
        dialog.setTitle("Authors with the same name");
        dialog.setHeaderText("Choose an existing author by ID" + (allowDifferent ? " or create a different person." : "."));
        return dialog.showAndWait();
    }

    public record AuthorChoice(AuthorResponse author) {
        @Override public String toString() { return author == null ? "Create a different person" : author.toString(); }
    }
}
