CREATE TABLE IF NOT EXISTS carts (
    customer_id BIGINT PRIMARY KEY CHECK (customer_id > 0)
);

CREATE TABLE IF NOT EXISTS cart_items (
    customer_id BIGINT NOT NULL REFERENCES carts(customer_id) ON DELETE CASCADE,
    book_id BIGINT NOT NULL CHECK (book_id > 0),
    quantity INT NOT NULL CHECK (quantity > 0),
    position INT NOT NULL,
    PRIMARY KEY (customer_id, book_id)
);

CREATE SEQUENCE IF NOT EXISTS order_id_seq;

CREATE TABLE IF NOT EXISTS orders (
    id BIGINT PRIMARY KEY CHECK (id > 0),
    customer_id BIGINT NOT NULL CHECK (customer_id > 0),
    status TEXT NOT NULL
        CHECK (status IN ('PENDING', 'RESERVED', 'CONFIRMED', 'FAILED', 'OUTCOME_UNKNOWN')),
    payment_reference TEXT,
    failure_reason TEXT,
    failure_code TEXT CHECK (failure_code IN ('OUT_OF_STOCK', 'PAYMENT_REFUSED')),
    CHECK (status <> 'CONFIRMED' OR payment_reference IS NOT NULL),
    CHECK (status <> 'FAILED' OR (failure_reason IS NOT NULL AND failure_code IS NOT NULL))
);

CREATE INDEX IF NOT EXISTS orders_customer_idx ON orders (customer_id, id DESC);

CREATE TABLE IF NOT EXISTS order_lines (
    order_id BIGINT NOT NULL REFERENCES orders(id),
    book_id BIGINT NOT NULL CHECK (book_id > 0),
    title TEXT NOT NULL CHECK (BTRIM(title) <> ''),
    unit_price_in_centimes BIGINT NOT NULL CHECK (unit_price_in_centimes >= 0),
    quantity INT NOT NULL CHECK (quantity > 0),
    position INT NOT NULL,
    PRIMARY KEY (order_id, book_id)
);
