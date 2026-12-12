package com.bookstore.order.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import com.bookstore.order.model.Cart;
import com.bookstore.order.model.CartItem;

public class PostgreSqlCartRepository implements CartRepository {
    private static final String FIND_CART =
            "SELECT c.customer_id, i.book_id, i.quantity FROM carts c "
          + "LEFT JOIN cart_items i ON i.customer_id = c.customer_id "
          + "WHERE c.customer_id = ? ORDER BY i.position";
    private static final String INSERT_CART =
            "INSERT INTO carts (customer_id) VALUES (?) ON CONFLICT DO NOTHING";
    private static final String LOCK_CART =
            "SELECT customer_id FROM carts WHERE customer_id = ? FOR UPDATE";
    private static final String DELETE_ITEMS =
            "DELETE FROM cart_items WHERE customer_id = ?";
    private static final String INSERT_ITEM =
            "INSERT INTO cart_items (customer_id, book_id, quantity, position) VALUES (?, ?, ?, ?)";
    private static final String DELETE_CART =
            "DELETE FROM carts WHERE customer_id = ?";

    private final DataSource dataSource;

    public PostgreSqlCartRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public Optional<Cart> findByCustomer(long customerId) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_CART)) {
            ps.setLong(1, customerId);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next())
                    return Optional.empty();

                Cart cart = new Cart(customerId);
                do {
                    long bookId = rs.getLong("book_id");
                    if (!rs.wasNull())
                        cart.addItem(bookId, rs.getInt("quantity"));
                } while (rs.next());
                return Optional.of(cart);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read the cart of customer " + customerId, e);
        }
    }

    @Override
    public void save(Cart cart) {
        long customerId = cart.getCustomerId();
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                execute(conn, INSERT_CART, customerId);
                execute(conn, LOCK_CART, customerId);
                execute(conn, DELETE_ITEMS, customerId);
                insertItems(conn, customerId, cart.getItems());
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not save the cart of customer " + customerId, e);
        }
    }

    @Override
    public void delete(long customerId) {
        try (Connection conn = dataSource.getConnection()) {
            execute(conn, DELETE_CART, customerId);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not delete the cart of customer " + customerId, e);
        }
    }

    private void insertItems(Connection conn, long customerId, List<CartItem> items) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_ITEM)) {
            int position = 0;
            for (CartItem item : items) {
                ps.setLong(1, customerId);
                ps.setLong(2, item.getBookId());
                ps.setInt(3, item.getQuantity());
                ps.setInt(4, position++);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void execute(Connection conn, String sql, long customerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, customerId);
            ps.execute();
        }
    }
}
