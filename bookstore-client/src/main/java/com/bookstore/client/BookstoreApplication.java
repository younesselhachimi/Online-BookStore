package com.bookstore.client;

import com.bookstore.client.api.GatewayClient;
import com.bookstore.client.api.AuthApi;
import com.bookstore.client.api.CatalogApi;
import com.bookstore.client.api.InventoryApi;
import com.bookstore.client.api.OrderApi;
import com.bookstore.client.api.SessionTokens;
import com.bookstore.client.controller.AuthController;
import com.bookstore.client.model.ClientSession;
import com.bookstore.client.navigation.Navigator;
import javafx.application.Application;
import javafx.stage.Stage;
import java.net.URI;
import java.time.Clock;

public final class BookstoreApplication extends Application {
    @Override public void start(Stage stage) {
        String gatewayUrl = System.getenv().getOrDefault("BOOKSTORE_GATEWAY_URL", "http://localhost:8080");
        GatewayClient gateway = new GatewayClient(URI.create(gatewayUrl));
        ClientSession session = new ClientSession();
        AuthApi authApi = new AuthApi(gateway);
        SessionTokens tokens = new SessionTokens(authApi::refresh, session, Clock.systemUTC());
        OrderApi orders = new OrderApi(gateway);
        Navigator navigator = new Navigator(stage, new CatalogApi(gateway), orders, orders,
                new InventoryApi(gateway), session, tokens);
        AuthController auth = new AuthController(authApi, session, navigator);
        stage.setTitle("Online Bookstore");
        auth.showLogin();
        stage.show();
    }

    public static void main(String[] args) { launch(args); }
}
