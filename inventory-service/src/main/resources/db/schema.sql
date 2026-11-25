CREATE TABLE IF NOT EXISTS stock (
    book_id BIGINT PRIMARY KEY,
    on_hand INT NOT NULL DEFAULT 0,
    held INT NOT NULL DEFAULT 0,
    CHECK (held >= 0),
    CHECK (on_hand >= held)
);

CREATE TABLE IF NOT EXISTS reservations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL UNIQUE,
    status ENUM('HELD', 'CONFIRMED', 'RELEASED') NOT NULL DEFAULT 'HELD'
);

CREATE TABLE IF NOT EXISTS reservation_items (
    reservation_id BIGINT NOT NULL,
    book_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    FOREIGN KEY (reservation_id) REFERENCES reservations(id),
    FOREIGN KEY (book_id) REFERENCES stock(book_id),    
    PRIMARY KEY (reservation_id, book_id),
    CHECK (quantity > 0)
);