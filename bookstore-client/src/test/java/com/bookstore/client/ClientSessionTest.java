package com.bookstore.client;

import com.bookstore.client.model.ClientSession;
import com.bookstore.client.model.ClientSession.LoginResponse;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClientSessionTest {
    @Test
    void storesClearsAndRedactsTheCompleteSession() {
        var login = new LoginResponse("A".repeat(43), 7, "ADMIN", "R".repeat(43),
                "2030-01-01T12:30:00Z", "2030-01-08T12:00:00Z");
        var session = new ClientSession();
        assertNull(session.getToken());
        session.setSession(login);
        assertTrue(session.isAdmin());
        assertEquals(login.token(), session.getToken());
        assertEquals(login.refreshToken(), session.getRefreshToken());
        assertFalse(login.toString().contains(login.token()));
        assertFalse(login.toString().contains(login.refreshToken()));
        session.clear();
        assertNull(session.getToken());
        assertNull(session.getRefreshToken());
        assertFalse(session.isAdmin());
    }
}
