package com.bookstore.inventory.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import javax.sql.DataSource;

import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;

public class MySqlInventoryRepository implements StockRepository, ReservationRepository {
    private static final String FIND_STOCK = 
            "SELECT book_id, on_hand, held FROM stock WHERE book_id = ?";
    private static final String UPDATE_STOCK = 
            "INSERT INTO stock (book_id, on_hand, held) VALUES (?, ?, 0) ON DUPLICATE KEY UPDATE on_hand = ?";
    private final DataSource dataSource;

    public MySqlInventoryRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public StockItem findStock(long bookId) {
        try(Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(FIND_STOCK)) {
                ps.setLong(1, bookId);  

                try(ResultSet rs = ps.executeQuery()) {
                    if (!rs.next())
                        return null;
                    return mapStock(rs);
                }
        } catch(SQLException e) {
            throw new IllegalStateException("Could not read stock for book " + bookId, e);
        }
    }

    private StockItem mapStock(ResultSet rs) throws SQLException {
        return new StockItem(
            rs.getLong("book_id"),
            rs.getInt("on_hand"),
            rs.getInt("held")
        );
    }

    @Override
    public StockItem updateStock(long bookId, int onHand) {
        try(Connection conn = dataSource.getConnection();
            PreparedStatement ps = conn.prepareStatement(UPDATE_STOCK)) {
                ps.setLong(1, bookId);
                ps.setInt(2, onHand);
                ps.setInt(3, onHand);

                ps.executeUpdate();
                return findStock(bookId);
        } catch(SQLException e) {
            if (e.getErrorCode() == 3819)
                throw new IllegalArgumentException("Invalid stock quantity for book " + bookId);
            throw new IllegalStateException("Could not update stock for book " + bookId, e);
        }
    }

    @Override
    public Reservation reserve(long orderId, List<StockRequest> requests) {
        // TODO Auto-generated method stub
        return null;
    }

    @Override
    public Reservation confirm(long orderId) {
        // TODO Auto-generated method stub
        return null;
    }

    @Override
    public Reservation release(long orderId) {
        // TODO Auto-generated method stub
        return null;
    }
}
