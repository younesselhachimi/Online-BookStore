package com.bookstore.inventory;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.InvalidTransitionException;
import com.bookstore.inventory.exception.OutOfStockException;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;
import com.bookstore.inventory.service.InventoryService;

class InventoryServiceTest {
    private InMemoryInventoryRepository fake;
    private InventoryService service;

    @BeforeEach
    void setUp() {
        fake = new InMemoryInventoryRepository();
        fake.updateStock(42, 5);
        fake.updateStock(43, 3);
        service = new InventoryService(fake, fake);
    }

    @Test
    void rejectsInvalidQuantity() {
        assertThrows(IllegalArgumentException.class, () -> new StockRequest(43, -13));
        assertThrows(IllegalArgumentException.class, () -> new StockRequest(43, 0));
    }

    @Test
    void shortageHoldsNothing() {
        List<StockRequest> lines = List.of(
                new StockRequest(42, 4),   
                new StockRequest(43, 5));   

        assertThrows(OutOfStockException.class, () -> service.reserve(1, lines));

        assertEquals(5, service.getStock(42).available()); 
        assertEquals(3, service.getStock(43).available());
    }

    @Test
    void releaseRestoresAvailability() {
        service.reserve(1, List.of(new StockRequest(42, 2)));
        assertEquals(3, service.getStock(42).available());

        service.releaseReservation(1);

        assertEquals(5, service.getStock(42).available());
    }

    @Test
    void confirmConsumesHeldStock() {
        service.reserve(1, List.of(new StockRequest(42, 2)));

        service.confirmReservation(1);

        StockItem item = service.getStock(42);
        assertEquals(3, item.getOnHand());
        assertEquals(0, item.getHeld());
    }

    @Test
    void twoBookReservationHoldsBoth() {
        service.reserve(1, List.of(
                new StockRequest(42, 1),
                new StockRequest(43, 1)));

        assertEquals(4, service.getStock(42).available());
        assertEquals(2, service.getStock(43).available());
    }

    @Test
    void confirmTwiceThrows() {
        service.reserve(1, List.of(new StockRequest(42, 2)));
        service.confirmReservation(1);

        assertThrows(InvalidTransitionException.class, () -> service.confirmReservation(1));
        assertEquals(3, service.getStock(42).getOnHand()); 
    }

    @Test
    void duplicateBookRejected() {
        List<StockRequest> lines = List.of(
                new StockRequest(42, 1),
                new StockRequest(42, 2));

        assertThrows(IllegalArgumentException.class, () -> service.reserve(1, lines));
        assertEquals(5, service.getStock(42).available());
    }

    @Test 
    void sameOrderTwiceConflicts() {
        service.reserve(5, List.of(
                new StockRequest(42, 1),
                new StockRequest(43, 1)));
                
        assertThrows(
            DuplicateReservationException.class, 
            () -> service.reserve(5, List.of(
                new StockRequest(42, 1),
                new StockRequest(43, 1)))
        );
    }
}
