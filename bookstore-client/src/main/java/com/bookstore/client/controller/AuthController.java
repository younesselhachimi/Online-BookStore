package com.bookstore.client.controller;

import com.bookstore.client.api.AuthApi;
import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.navigation.Navigator;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class AuthController {
    private final AuthApi authApi;
    private final ClientSession session;
    private final Navigator navigator;
    private final TextField email = new TextField();
    private final PasswordField password = new PasswordField();
    private final Button signIn = new Button("Sign in");
    private final Button register = new Button("Register");
    private final Label status = new Label();
    private final VBox view;

    public AuthController(AuthApi authApi, ClientSession session, Navigator navigator) {
        this.authApi = authApi;
        this.session = session;
        this.navigator = navigator;
        Label emailLabel = new Label("Email");
        emailLabel.setLabelFor(email);
        Label passwordLabel = new Label("Password");
        passwordLabel.setLabelFor(password);
        Label hint = new Label("New here? Register with a password of 15–128 characters.");
        hint.setWrapText(true);
        hint.getStyleClass().add("muted");
        status.setWrapText(true);
        signIn.setDefaultButton(true);
        signIn.setOnAction(event -> onLogin());
        register.setOnAction(event -> onRegister());
        view = new VBox(10, emailLabel, email, passwordLabel, password, hint,
                new HBox(8, signIn, register), status);
        view.setPadding(new Insets(24));
    }

    public void showLogin() { showLogin(""); }

    private void showLogin(String message) {
        password.clear();
        setFormBusy(false);
        status.setText(message);
        navigator.showLogin(view);
        email.requestFocus();
    }

    private void onLogin() {
        submitCredentials(authApi::login, login -> {
            session.setSession(login);
            if (session.isAdmin()) navigator.showAdminHome(this::onLogout);
            else navigator.showCatalog(this::onLogout);
        }, "Signing in…");
    }

    private void onRegister() {
        submitCredentials(authApi::register, unused -> {
            status.setText("Account created. Enter your password to sign in.");
            password.requestFocus();
        }, "Creating account…");
    }

    private void onLogout() {
        ClientSession.Snapshot previous = session.snapshot();
        if (previous == null) { // A rejected or uncertain refresh already ended the session.
            finishLogout(session.generation(), "Your session expired. Please sign in again.");
            return;
        }
        String refreshToken = previous.login().refreshToken();
        // Invalidate locally first so no in-flight refresh can store new tokens.
        if (!session.clearIf(previous.generation())) return;
        long signedOutGeneration = session.generation();
        runInBackground(() -> {
            authApi.logout(refreshToken);
            return null;
        }, unused -> finishLogout(signedOutGeneration, "Signed out."),
                error -> finishLogout(signedOutGeneration,
                        "Signed out locally. Server session revocation could not be confirmed."));
    }

    private void finishLogout(long signedOutGeneration, String message) {
        // An old logout must not clear or replace a newer login.
        if (!session.isSignedOutAt(signedOutGeneration)) return;
        email.clear();
        showLogin(message);
    }

    private <T> void submitCredentials(CredentialsAction<T> action, Consumer<T> success, String busyMessage) {
        // Read controls on the JavaFX application thread; preserve the password exactly.
        String address = email.getText().strip();
        String secret = password.getText();
        if (address.isEmpty() || secret.isEmpty()) {
            status.setText("Enter your email and password.");
            return;
        }
        password.clear();
        setFormBusy(true);
        status.setText(busyMessage);
        runInBackground(() -> action.run(address, secret), result -> {
            setFormBusy(false);
            success.accept(result);
        }, error -> {
            setFormBusy(false);
            status.setText(errorMessage(error));
            password.requestFocus();
        });
    }

    private void setFormBusy(boolean busy) {
        email.setDisable(busy);
        password.setDisable(busy);
        signIn.setDisable(busy);
        register.setDisable(busy);
    }

    private static <T> void runInBackground(Callable<T> operation, Consumer<T> success, Consumer<Throwable> failure) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        task.setOnSucceeded(event -> success.accept(task.getValue()));
        task.setOnFailed(event -> failure.accept(task.getException()));
        Thread worker = new Thread(task, "bookstore-auth");
        worker.setDaemon(true);
        worker.start();
    }

    private static String errorMessage(Throwable error) {
        if (error instanceof GatewayException gatewayError) {
            return switch (gatewayError.getStatusCode()) {
                case 400 -> "Check your email and password. Registration requires 15–128 password characters.";
                case 401 -> "Email or password is incorrect.";
                case 409 -> "This email is already registered.";
                case 502, 503, 504 -> "The authentication service is unavailable. Try again shortly.";
                default -> "The server could not complete the request.";
            };
        }
        if (error instanceof IOException) return "Could not complete the request. Check the connection and try again.";
        return "The request failed. Try again.";
    }

    @FunctionalInterface
    private interface CredentialsAction<T> {
        T run(String address, String secret) throws IOException, InterruptedException;
    }
}
