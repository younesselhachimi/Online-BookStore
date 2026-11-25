package com.bookstore.inventory.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import com.bookstore.inventory.exception.DuplicateReservationException;
import com.bookstore.inventory.exception.InvalidTransitionException;
import com.bookstore.inventory.exception.OutOfStockException;
import com.bookstore.inventory.exception.ReservationNotFoundException;
import com.bookstore.inventory.exception.StockNotFoundException;
import com.bookstore.inventory.model.Reservation;
import com.bookstore.inventory.model.StockItem;
import com.bookstore.inventory.model.StockRequest;

public class MySqlInventoryRepository implements StockRepository, ReservationRepository {
    private static final String FIND_STOCK = 
            "SELECT book_id, on_hand, held FROM stock WHERE book_id = ?";
    private static final String UPDATE_STOCK = 
            "INSERT INTO stock (book_id, on_hand, held) VALUES (?, ?, 0) ON DUPLICATE KEY UPDATE on_hand = ?";
    private static final String INSERT_RESERVATION = 
            "INSERT INTO reservations (order_id, status) VALUES (?, 'HELD')";
    private static final String HOLD_STOCK = 
            "UPDATE stock SET held = held + ? WHERE book_id = ? AND on_hand - held >= ?";
    private static final String INSERT_ITEM = 
            "INSERT INTO reservation_items (reservation_id, book_id, quantity) VALUES (?, ?, ?)";
    private static final String FINISH_RESERVATION =
            "UPDATE reservations SET status = ? WHERE order_id = ? AND status = 'HELD'";
    private static final String RESERVATION_EXISTS =
            "SELECT 1 FROM reservations WHERE order_id = ?";
    private static final String FIND_ITEMS =
            "SELECT ri.book_id, ri.quantity FROM reservation_items ri "
        + "JOIN reservations r ON r.id = ri.reservation_id WHERE r.order_id = ?";
    private static final String CONFIRM_STOCK =
            "UPDATE stock SET on_hand = on_hand - ?, held = held - ? WHERE book_id = ?";
    private static final String RELEASE_STOCK =
            "UPDATE stock SET held = held - ? WHERE book_id = ?";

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
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);

            try {
                long reservationId = insertReservation(conn, orderId);
                for (StockRequest line : requests) {
                    holdLine(conn, line);
                    insertItem(conn, reservationId, line);
                }
                conn.commit();
                return new Reservation(orderId, requests);
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                throw new DuplicateReservationException("Order " + orderId + " is already reserved");
            }
            throw new IllegalStateException("Could not reserve the order " + orderId, e);
        }
    }

    private long insertReservation(Connection conn, long orderId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
            INSERT_RESERVATION, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, orderId);
                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
    }

    private void holdLine(Connection conn, StockRequest line) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(HOLD_STOCK)) {
            ps.setInt(1, line.getQuantity());
            ps.setLong(2, line.getBookId());
            ps.setInt(3, line.getQuantity());
            int rows = ps.executeUpdate();
            
            if (rows == 0) {
                if (!stockExists(conn, line.getBookId())) {
                    throw new StockNotFoundException("No stock found for book " + line.getBookId());
                }
                throw new OutOfStockException("Book " + line.getBookId() + " is out of stock.");
            }
        }
    }

    private boolean stockExists(Connection conn, long bookId) throws SQLException {
        try(PreparedStatement ps = conn.prepareStatement(FIND_STOCK)) {
            ps.setLong(1, bookId);
            
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void insertItem(Connection conn, long reservationId, StockRequest line) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_ITEM)) {
            ps.setLong(1, reservationId);
            ps.setLong(2, line.getBookId());
            ps.setInt(3, line.getQuantity());
            ps.executeUpdate();
        }
    }

    @Override
    public Reservation confirm(long orderId) {
        return finish(orderId, Reservation.Status.CONFIRMED);
    }

    @Override
    public Reservation release(long orderId) {
        return finish(orderId, Reservation.Status.RELEASED);
    }

    private boolean reservationExists(Connection conn, long orderId) throws SQLException {
        try(PreparedStatement ps = conn.prepareStatement(RESERVATION_EXISTS)) {
            ps.setLong(1, orderId);
            
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private void changeStatus(Connection conn, long orderId, Reservation.Status newStatus) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FINISH_RESERVATION)) {
            ps.setString(1, newStatus.name());
            ps.setLong(2, orderId);

            if (ps.executeUpdate() == 0) {
                if (!reservationExists(conn, orderId))
                    throw new ReservationNotFoundException("Couldnt find the reservation " + orderId);
                throw new InvalidTransitionException("Reservation " + orderId + " is not HELD");
            }
        }
    }

    private List<StockRequest> findItems(Connection conn, long orderId) throws SQLException {
        List<StockRequest> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(FIND_ITEMS)) {
            ps.setLong(1, orderId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long bookId = rs.getLong("book_id");
                    int quantity = rs.getInt("quantity");
                    items.add(new StockRequest(bookId, quantity));
                }
            }
        }
        return items;
    }

    private void adjustForFinish(Connection conn, StockRequest item, Reservation.Status newStatus) throws SQLException {
        if (newStatus == Reservation.Status.CONFIRMED) {
            try (PreparedStatement ps = conn.prepareStatement(CONFIRM_STOCK)) {
                ps.setInt(1, item.getQuantity());
                ps.setInt(2, item.getQuantity());
                ps.setLong(3, item.getBookId());
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = conn.prepareStatement(RELEASE_STOCK)) {
                ps.setInt(1, item.getQuantity());
                ps.setLong(2, item.getBookId());
                ps.executeUpdate();
            }
        }
    }

    private Reservation finish(long orderId, Reservation.Status newStatus) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                changeStatus(conn, orderId, newStatus);    
                List<StockRequest> items = findItems(conn, orderId);
                for (StockRequest item : items) {
                    adjustForFinish(conn, item, newStatus);
                }
                conn.commit();
                Reservation r = new Reservation(orderId, items);
                return newStatus == Reservation.Status.CONFIRMED ? r.confirm() : r.release();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not finish reservation " + orderId, e);
        }
    }
}
