package com.bookstore.auth.repository;

import com.bookstore.auth.model.PasswordHash;
import com.bookstore.auth.model.Role;
import com.bookstore.auth.model.User;

public interface UserRepository {

    // Returns null when no user exists. Email must be normalized with User.normalizeEmail().
    User findByEmail(String normalizedEmail);

    // Returns null when no user exists.
    User findById(long id);

    // Generates the ID and returns the saved user.
    // Throws EmailAlreadyUsedException if the normalized email already exists.
    User add(String normalizedEmail, PasswordHash passwordHash, Role role);
}
