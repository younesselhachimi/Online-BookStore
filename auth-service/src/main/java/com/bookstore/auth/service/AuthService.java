package com.bookstore.auth.service;

import com.bookstore.auth.exception.AuthenticationException;
import com.bookstore.auth.exception.EmailAlreadyUsedException;
import com.bookstore.auth.model.*;
import com.bookstore.auth.repository.UserRepository;

import java.util.Objects;
import java.util.regex.Pattern;

public final class AuthService {

    private static final Pattern EMAIL = Pattern.compile("(?U)[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final String INVALID_CREDENTIALS = "Invalid email or password";
    private static final int MIN_PASSWORD_LENGTH = 15;
    private static final int MAX_PASSWORD_LENGTH = 128;

    private final UserRepository users;
    private final PasswordHasher passwords;
    private final TokenService tokens;

    public AuthService(UserRepository users, PasswordHasher passwords, TokenService tokens) {
        this.users = Objects.requireNonNull(users);
        this.passwords = Objects.requireNonNull(passwords);
        this.tokens = Objects.requireNonNull(tokens);
    }

    public User register(String email, char[] password) {
        String normalized = validatedEmail(email);
        requireRegistrationPassword(password);
        if (users.findByEmail(normalized) != null) {
            throw new EmailAlreadyUsedException();
        }
        PasswordHash hash = passwords.hash(password);
        // The repository must also enforce email uniqueness during insertion.
        return users.add(normalized, hash, Role.CUSTOMER);
    }

    public SessionResult login(String email, char[] password) {
        String normalized;
        try {
            normalized = validatedEmail(email);
        } catch (IllegalArgumentException exception) {
            throw new AuthenticationException(INVALID_CREDENTIALS);
        }
        if (password == null || password.length == 0
                || Character.codePointCount(password, 0, password.length) > MAX_PASSWORD_LENGTH) {
            throw new AuthenticationException(INVALID_CREDENTIALS);
        }
        User user = users.findByEmail(normalized);
        if (user == null || !passwords.verify(password, user.passwordHash())) {
            throw new AuthenticationException(INVALID_CREDENTIALS);
        }
        String rawToken = tokens.issueToken(user.id());
        return new SessionResult(rawToken, user.id(), user.role());
    }

    private static String validatedEmail(String email) {
        String normalized = User.normalizeEmail(email);
        if (!EMAIL.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid email format");
        }
        return normalized;
    }

    private static void requireRegistrationPassword(char[] password) {
        if (password == null) {
            throw new IllegalArgumentException("Password is required");
        }
        int length = Character.codePointCount(password, 0, password.length);
        if (length < MIN_PASSWORD_LENGTH || length > MAX_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must contain 15 to 128 characters");
        }
        for (char character : password) {
            if (!Character.isWhitespace(character)) return;
        }
        throw new IllegalArgumentException("Password must not be blank");
    }
}
