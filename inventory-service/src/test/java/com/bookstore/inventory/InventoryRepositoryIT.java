package com.bookstore.inventory;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.InvalidTransitionException;
import com.bookstore.inventory.exception.OutOfStockException;
import com.bookstore.inventory.exception.ReservationNotFoundException;
import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockRequest;
import com.bookstore.inventory.repository.MySqlInventoryRepository;
import com.mysql.cj.jdbc.MysqlDataSource;

@Testcontainers 
public class InventoryRepositoryIT {
    @Container 
    static MySQLContainer<?> mysql = new MySQLContainer<>("mysql:8.0")
                .withInitScript("db/schema.sql");

    private static MySqlInventoryRepository repo;

    @BeforeAll 
    static void setUp() {
        MysqlDataSource ds = new MysqlDataSource();
        ds.setURL(mysql.getJdbcUrl());
        ds.setUser(mysql.getUsername());
        ds.setPassword(mysql.getPassword());

        repo = new MySqlInventoryRepository(ds);
    }

    @Test 
    void updateAndFind() {
        repo.updateStock(42L, 5);

        assertEquals(5, repo.findStock(42L).getOnHand());
        assertEquals(0, repo.findStock(42L).getHeld());
    }

    @Test
    void updateExistingRow() {
        repo.updateStock(43L, 5);
        repo.updateStock(43L, 8);

        assertEquals(8, repo.findStock(43L).getOnHand());
    }

    @Test
    void negativeStockRejected() {
        assertThrows(
            IllegalArgumentException.class,
            () -> repo.updateStock(44L, -1)
        );
    }

    @Test 
    void missingBookReturnNull() {
        assertNull(repo.findStock(11L));
    }

    @Test 
    void reserveHoldsStock() {
        repo.updateStock(100L, 5);
        repo.reserve(1L, List.of(new StockRequest(100L, 2)));
        
        assertEquals(2, repo.findStock(100L).getHeld());
        assertEquals(3, repo.findStock(100L).available());
    }

    @Test 
    void shortageRollsBackAllLines() {
        repo.updateStock(101L, 5);
        repo.updateStock(102L, 1);

        assertThrows(
            OutOfStockException.class, 
            () -> repo.reserve(2L, List.of(new StockRequest(101L, 2), new StockRequest(102L, 3)))
        );
        assertEquals(0, repo.findStock(101L).getHeld());
    }

    @Test 
    void sameOrderTwiceConfilicts() {
        repo.updateStock(103L, 3);
        repo.reserve(3L, List.of(new StockRequest(103L, 1)));

        assertThrows(
            DuplicateReservationException.class,
            () -> repo.reserve(3L, List.of(new StockRequest(103L, 1)))
        );
    }

    @Test 
    void updateKeepHeld() {
        repo.updateStock(104L, 5);
        repo.reserve(4L, List.of(new StockRequest(104L, 2)));
        repo.updateStock(104L, 10);

        assertEquals(2, repo.findStock(104L).getHeld());
    }

    @Test 
    void updateBeloHeldRejected() {
        repo.updateStock(105L, 5);
        repo.reserve(5L, List.of(new StockRequest(105L, 2)));
        
        assertThrows(IllegalArgumentException.class,
            () -> repo.updateStock(105L, 1)
        );
    }

    @Test 
    void confirmConsumesStock() {
        repo.updateStock(106L, 5);
        repo.reserve(6L, List.of(new StockRequest(106L, 2)));
        repo.confirm(6L);

        assertEquals(3, repo.findStock(106L).getOnHand());
        assertEquals(0, repo.findStock(106L).getHeld());
    }

    @Test 
    void releaseRestoresAvailability() {
        repo.updateStock(107L, 5);
        repo.reserve(7L, List.of(new StockRequest(107L, 2)));
        repo.release(7L);

        assertEquals(5, repo.findStock(107L).getOnHand());
        assertEquals(0, repo.findStock(107L).getHeld());
        assertEquals(5, repo.findStock(107L).available());
    }

    @Test 
    void confirmTwiceConflicts() {
        repo.updateStock(108L, 5);
        repo.reserve(8L, List.of(new StockRequest(108L, 2)));
        repo.confirm(8L);
        
        assertThrows(
            InvalidTransitionException.class,
            () -> repo.confirm(8L)
        );
        assertEquals(3, repo.findStock(108L).getOnHand());
    }

    @Test 
    void confirmUnknownOrder() {
        assertThrows(
            ReservationNotFoundException.class,
            () -> repo.confirm(9L)
        );
    }

    @Test
    void twoOrdersCannotReserveLastCopy() throws Exception {
        repo.updateStock(110L, 1);
        
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Reservation> a = () -> { start.await(); return repo.reserve(10L, List.of(new StockRequest(110L, 1))); };
        Callable<Reservation> b = () -> { start.await(); return repo.reserve(11L, List.of(new StockRequest(110L, 1))); };

        Future<Reservation> fa = pool.submit(a);
        Future<Reservation> fb = pool.submit(b);
        start.countDown();

        int ok = 0, outOfStock = 0;
        for (Future<Reservation> f : List.of(fa, fb)) {
            try { f.get(); ok++; }
            catch (ExecutionException e) {
                if (e.getCause() instanceof OutOfStockException) outOfStock++;
            }
        }
        pool.shutdown();

        assertEquals(1, ok);
        assertEquals(1, outOfStock);
        assertEquals(1, repo.findStock(110L).getHeld());
    }
}
