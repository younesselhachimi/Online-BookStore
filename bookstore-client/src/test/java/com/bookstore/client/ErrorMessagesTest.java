package com.bookstore.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.bookstore.client.api.GatewayClient.GatewayException;
import com.bookstore.client.controller.ErrorMessages;

class ErrorMessagesTest {

    @ParameterizedTest
    @CsvSource({"400, rejected", "401, Sign in again", "403, administrator", "404, not found",
            "409, conflicts", "503, unavailable", "500, unavailable"})
    void statusGivesAClearMessage(int status, String expected) {
        String message = ErrorMessages.describe(new GatewayException(status, "ANY", "cid-3"));

        assertTrue(message.contains(expected), message);
        assertTrue(message.endsWith("Reference: cid-3."));
    }

    @ParameterizedTest
    @CsvSource({"ROUTE_NOT_FOUND,operation is unavailable", "NOT_FOUND,operation is unavailable",
            "BOOK_NOT_FOUND,book no longer exists", "ORDER_NOT_FOUND,order was not found",
            "STOCK_NOT_FOUND,No stock record"})
    void distinguishesMissingRoutesFromMissingRecords(String code, String expected) {
        String message = ErrorMessages.describe(new GatewayException(404, code, "test-reference"));
        assertTrue(message.contains(expected), message);
        assertTrue(message.contains("test-reference"));
    }

    @Test
    void validationMessageIsShownAsIs() {
        assertEquals("Quantity must be positive.",
                ErrorMessages.describe(new IllegalArgumentException("Quantity must be positive")));
    }

    @Test
    void connectionDetailsAreHidden() {
        String message = ErrorMessages.describe(new IOException("Connection refused: localhost/127.0.0.1:8080"));

        assertTrue(message.contains("Could not reach the bookstore"));
        assertFalse(message.contains("127.0.0.1"));
    }
}
