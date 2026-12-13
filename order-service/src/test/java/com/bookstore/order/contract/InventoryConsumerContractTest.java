package com.bookstore.order.contract;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.bookstore.order.client.HttpInventoryClient;
import com.bookstore.order.client.ReservationStatus;
import com.bookstore.order.exception.ServiceUnavailableException;
import com.bookstore.order.model.OrderLine;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class InventoryConsumerContractTest {
    private static final Path CONTRACTS = Path.of("..", "contracts", "inventory-api").toAbsolutePath().normalize();

    @RegisterExtension
    static WireMockExtension inventory = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort().usingFilesUnderDirectory(CONTRACTS.toString()))
            .build();

    private final HttpInventoryClient client = new HttpInventoryClient(
            HttpClient.newHttpClient(), inventory.baseUrl(), Duration.ofSeconds(2));

    @AfterEach
    void everyRequestMatchedAContract() {
        assertTrue(inventory.findAllUnmatchedRequests().isEmpty(), "A request matched no contract.");
    }

    @Test
    void everyContractFileIsLoaded() throws IOException {
        try (Stream<Path> files = Files.list(CONTRACTS.resolve("mappings"))) {
            assertEquals(files.count(), inventory.getStubMappings().size());
        }
    }

    @Test
    void heldReservationIsReserved() {
        assertEquals(ReservationStatus.RESERVED, client.reserve(101, List.of(line(7, 2))));
    }

    @Test
    void shortageIsOutOfStock() {
        assertEquals(ReservationStatus.OUT_OF_STOCK, client.reserve(102, List.of(line(8, 3))));
    }

    @Test
    void unknownBookIsOutOfStock() {
        assertEquals(ReservationStatus.OUT_OF_STOCK, client.reserve(103, List.of(line(999, 1))));
    }

    @Test
    void sameOrderTwiceIsUncertain() {
        assertThrows(ServiceUnavailableException.class, () -> client.reserve(104, List.of(line(7, 1))));
    }

    @Test
    void heldReservationIsConfirmed() {
        assertDoesNotThrow(() -> client.confirm(105));
    }

    @Test
    void heldReservationIsReleased() {
        assertDoesNotThrow(() -> client.release(106));
    }

    @Test
    void confirmingUnknownOrderIsUncertain() {
        assertThrows(ServiceUnavailableException.class, () -> client.confirm(999));
    }

    private static OrderLine line(long bookId, int quantity) {
        return new OrderLine(bookId, "Book " + bookId, 100, quantity);
    }
}
