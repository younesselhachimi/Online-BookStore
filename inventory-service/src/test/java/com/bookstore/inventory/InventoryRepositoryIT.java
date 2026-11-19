package com.bookstore.inventory;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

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
}
