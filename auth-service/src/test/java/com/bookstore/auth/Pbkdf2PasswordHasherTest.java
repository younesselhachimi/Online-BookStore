package com.bookstore.auth;

import com.bookstore.auth.model.PasswordHash;
import com.bookstore.auth.service.Pbkdf2PasswordHasher;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Pbkdf2PasswordHasherTest {

    private final Pbkdf2PasswordHasher hasher = new Pbkdf2PasswordHasher();

    @Test
    void verifiesPasswordsWithoutTrimmingOrChangingCharacters() {
        char[] password = "  mot de passe \u00e9  ".toCharArray();
        PasswordHash stored = hasher.hash(password);
        assertTrue(hasher.verify(password, stored));
        assertFalse(hasher.verify("mot de passe \u00e9".toCharArray(), stored));
        assertFalse(hasher.verify("another password".toCharArray(), stored));
    }

    @Test
    void usesDifferentSaltsForTheSamePassword() {
        char[] password = "same password".toCharArray();
        PasswordHash first = hasher.hash(password);
        PasswordHash second = hasher.hash(password);
        assertNotEquals(first.salt(), second.salt());
        assertNotEquals(first.hash(), second.hash());
        assertTrue(hasher.verify(password, first));
        assertTrue(hasher.verify(password, second));
    }

    @Test
    void verifiesUsingStoredParameters() {
        // Fixed test vector: 2 iterations and 128 bits. New hashes use production defaults.
        PasswordHash stored = new PasswordHash("PBKDF2WithHmacSHA256", 2, 128,
                "c2FsdA==", "rk0Mla9rRtMtCt/5KPBt0A==");
        assertTrue(hasher.verify("password".toCharArray(), stored));
        assertFalse(hasher.verify("incorrect".toCharArray(), stored));
    }

    @Test
    void rejectsMissingInputs() {
        assertThrows(IllegalArgumentException.class, () -> hasher.hash(null));
        assertThrows(IllegalArgumentException.class, () -> hasher.hash(new char[0]));
        assertThrows(IllegalArgumentException.class,
                () -> hasher.verify("password".toCharArray(), null));
    }
}
