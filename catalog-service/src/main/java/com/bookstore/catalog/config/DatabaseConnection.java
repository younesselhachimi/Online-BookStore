package com.bookstore.catalog.config;

/*
Its responsibility is to open a connection to the database.
the repositories will use that connection to execute SQL.
*/

import java.sql.Connection; // represents an open connection to the database.
import java.sql.DriverManager; // finds the JDBC driver matching the URL and asks it to connect.
import java.sql.SQLException;

public class DatabaseConnection {

    private final String url; // Database type, server address, port,or  database name
    private final String username; // PostgreSQL account used to connect
    private final String password;

    public DatabaseConnection(String url,
                              String username,
                              String password) {

        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException(
                    "Database URL must not be blank"
            );
        }

        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException(
                    "Database username must not be blank"
            );
        }

        if (password == null) {
            throw new IllegalArgumentException(
                    "Database password must not be null"
            );
        }

        this.url = url;
        this.username = username;
        this.password = password;
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(
                url,
                username,
                password
        );
    }
}