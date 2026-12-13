package com.bookstore.client.api;

import com.bookstore.client.model.ClientSession.LoginResponse;
import java.io.IOException;
import java.util.Map;

public final class AuthApi {
    private final GatewayClient gateway;

    public AuthApi(GatewayClient gateway) { this.gateway = gateway; }

    public long register(String email, String password) throws IOException, InterruptedException {
        RegisterResponse result = gateway.send("POST", "/auth/register",
                Map.of("email", email, "password", password), null, RegisterResponse.class);
        if (result == null || result.userId() <= 0) {
            throw new IOException("Auth returned an invalid registration response");
        }
        return result.userId();
    }

    public LoginResponse login(String email, String password) throws IOException, InterruptedException {
        LoginResponse result = gateway.send("POST", "/auth/login",
                Map.of("email", email, "password", password), null, LoginResponse.class);
        if (result == null) throw new IOException("Auth returned an empty login response");
        return result;
    }

    public LoginResponse refresh(String refreshToken) throws IOException, InterruptedException {
        LoginResponse result = gateway.send("POST", "/auth/refresh",
                Map.of("refreshToken", refreshToken), null, LoginResponse.class);
        if (result == null) throw new IOException("Auth returned an empty refresh response");
        return result;
    }

    public void logout(String refreshToken) throws IOException, InterruptedException {
        gateway.send("POST", "/auth/logout", Map.of("refreshToken", refreshToken), null, Void.class);
    }

    private record RegisterResponse(long userId) { }
}
