package com.bookstore.auth.service;

import com.bookstore.auth.model.PasswordHash;

public interface PasswordHasher {
    PasswordHash hash(char[] password);
    boolean verify(char[] password, PasswordHash stored);
}
