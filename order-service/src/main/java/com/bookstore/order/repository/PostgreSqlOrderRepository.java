package com.bookstore.order.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.sql.DataSource;

import com.bookstore.order.model.FailureCode;
import com.bookstore.order.model.Order;
import com.bookstore.order.model.OrderLine;
import com.bookstore.order.model.OrderStatus;

public class PostgreSqlOrderRepository implements OrderRepository {
    private static final String NEXT_ID = "SELECT nextval('order_id_seq')";
    private static final String INSERT_ORDER =
            "INSERT INTO orders (id, customer_id, status, payment_reference, failure_reason, failure_code) "
          + "VALUES (?, ?, ?, ?, ?, ?)";
    private static final String INSERT_LINE =
            "INSERT INTO order_lines (order_id, book_id, title, unit_price_in_centimes, quantity, position) "
          + "VALUES (?, ?, ?, ?, ?, ?)";
    private static final String UPDATE_STATUS =
            "UPDATE orders SET status = ?, payment_reference = ?, failure_reason = ?, failure_code = ? WHERE id = ?";
    private static final String SELECT_ORDERS =
            "SELECT o.id, o.customer_id, o.status, o.payment_reference, o.failure_reason, o.failure_code, "
          + "l.book_id, l.title, l.unit_price_in_centimes, l.quantity "
          + "FROM orders o JOIN order_lines l ON l.order_id = o.id ";
    private static final String UNIQUE_VIOLATION = "23505";

    private final DataSource dataSource;

    public PostgreSqlOrderRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public long nextId() {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(NEXT_ID);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getLong(1);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not get a new order id", e);
        }
    }

    @Override
    public void create(Order order) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                insertOrder(conn, order);
                insertLines(conn, order);
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (UNIQUE_VIOLATION.equals(e.getSQLState()))
                throw new IllegalStateException("Order " + order.getId() + " already exists.", e);
            throw new IllegalStateException("Could not create order " + order.getId(), e);
        }
    }

    @Override
    public void updateStatus(Order order) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(UPDATE_STATUS)) {
            ps.setString(1, order.getStatus().name());
            ps.setString(2, order.getPaymentReference());
            ps.setString(3, order.getFailureReason());
            ps.setString(4, codeName(order));
            ps.setLong(5, order.getId());

            if (ps.executeUpdate() == 0)
                throw new IllegalStateException("Order " + order.getId() + " does not exist.");
        } catch (SQLException e) {
            throw new IllegalStateException("Could not update order " + order.getId(), e);
        }
    }

    @Override
    public Optional<Order> findById(long orderId) {
        List<Order> found = load("WHERE o.id = ? ORDER BY l.position", orderId);
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    @Override
    public List<Order> findByCustomer(long customerId) {
        return load("WHERE o.customer_id = ? ORDER BY o.id DESC, l.position", customerId);
    }

    @Override
    public List<Order> findAll() {
        return load("ORDER BY o.id DESC, l.position", null);
    }

    private void insertOrder(Connection conn, Order order) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_ORDER)) {
            ps.setLong(1, order.getId());
            ps.setLong(2, order.getCustomerId());
            ps.setString(3, order.getStatus().name());
            ps.setString(4, order.getPaymentReference());
            ps.setString(5, order.getFailureReason());
            ps.setString(6, codeName(order));
            ps.executeUpdate();
        }
    }

    private void insertLines(Connection conn, Order order) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT_LINE)) {
            int position = 0;
            for (OrderLine line : order.getLines()) {
                ps.setLong(1, order.getId());
                ps.setLong(2, line.getBookId());
                ps.setString(3, line.getTitle());
                ps.setLong(4, line.getUnitPriceInCentimes());
                ps.setInt(5, line.getQuantity());
                ps.setInt(6, position++);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private List<Order> load(String filter, Long parameter) {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_ORDERS + filter)) {
            if (parameter != null)
                ps.setLong(1, parameter);

            try (ResultSet rs = ps.executeQuery()) {
                return mapOrders(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read orders", e);
        }
    }

    private static String codeName(Order order) {
        return order.getFailureCode() == null ? null : order.getFailureCode().name();
    }

    private static FailureCode failureCode(String value) {
        return value == null ? null : FailureCode.valueOf(value);
    }

    private List<Order> mapOrders(ResultSet rs) throws SQLException {
        Map<Long, OrderRows> rowsById = new LinkedHashMap<>();
        while (rs.next()) {
            long id = rs.getLong("id");
            OrderRows rows = rowsById.get(id);
            if (rows == null) {
                rows = new OrderRows(rs.getLong("customer_id"),
                        OrderStatus.valueOf(rs.getString("status")),
                        rs.getString("payment_reference"),
                        rs.getString("failure_reason"),
                        failureCode(rs.getString("failure_code")));
                rowsById.put(id, rows);
            }
            rows.lines.add(new OrderLine(rs.getLong("book_id"), rs.getString("title"),
                    rs.getLong("unit_price_in_centimes"), rs.getInt("quantity")));
        }

        List<Order> orders = new ArrayList<>();
        for (Map.Entry<Long, OrderRows> entry : rowsById.entrySet()) {
            OrderRows rows = entry.getValue();
            orders.add(Order.restore(entry.getKey(), rows.customerId, rows.lines,
                    rows.status, rows.paymentReference, rows.failureReason, rows.failureCode));
        }
        return orders;
    }

    private static final class OrderRows {
        private final long customerId;
        private final OrderStatus status;
        private final String paymentReference;
        private final String failureReason;
        private final FailureCode failureCode;
        private final List<OrderLine> lines = new ArrayList<>();

        private OrderRows(long customerId, OrderStatus status, String paymentReference, String failureReason,
                          FailureCode failureCode) {
            this.customerId = customerId;
            this.status = status;
            this.paymentReference = paymentReference;
            this.failureReason = failureReason;
            this.failureCode = failureCode;
        }
    }
}
