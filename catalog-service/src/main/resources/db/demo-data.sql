INSERT INTO categories (id, name) OVERRIDING SYSTEM VALUE VALUES
    (1, 'Science fiction'),
    (2, 'Classics'),
    (3, 'Fantasy'),
    (4, 'Programming'),
    (5, 'History'),
    (6, 'Fiction');

INSERT INTO authors (id, name, birth_date, nationality) OVERRIDING SYSTEM VALUE VALUES
    (1, 'Frank Herbert', DATE '1920-10-08', 'American'),
    (2, 'George Orwell', DATE '1903-06-25', 'British'),
    (3, 'Harper Lee', DATE '1926-04-28', 'American'),
    (4, 'Jane Austen', DATE '1775-12-16', 'British'),
    (5, 'J. R. R. Tolkien', DATE '1892-01-03', 'British'),
    (6, 'Robert C. Martin', DATE '1952-12-05', 'American'),
    (7, 'Erich Gamma', DATE '1961-03-13', 'Swiss'),
    (8, 'Joshua Bloch', DATE '1961-08-28', 'American'),
    (9, 'Antoine de Saint-Exupéry', DATE '1900-06-29', 'French'),
    (10, 'Paulo Coelho', DATE '1947-08-24', 'Brazilian'),
    (11, 'Yuval Noah Harari', DATE '1976-02-24', 'Israeli'),
    (12, 'J. K. Rowling', DATE '1965-07-31', 'British'),
    (13, 'Albert Camus', DATE '1913-11-07', 'French'),
    (14, 'F. Scott Fitzgerald', DATE '1896-09-24', 'American');

INSERT INTO books (id, title, author_id, category_id, price_in_centimes, cover_reference) OVERRIDING SYSTEM VALUE VALUES
    (1, 'Dune', 1, 1, 12000, 'https://covers.openlibrary.org/b/isbn/9780441013593-L.jpg'),
    (2, '1984', 2, 1, 8500, 'https://covers.openlibrary.org/b/isbn/9780451524935-L.jpg'),
    (3, 'To Kill a Mockingbird', 3, 2, 9500, 'https://covers.openlibrary.org/b/isbn/9780061120084-L.jpg'),
    (4, 'Pride and Prejudice', 4, 2, 7000, 'https://covers.openlibrary.org/b/isbn/9780141439518-L.jpg'),
    (5, 'The Hobbit', 5, 3, 11000, 'https://covers.openlibrary.org/b/isbn/9780547928227-L.jpg'),
    (6, 'Clean Code', 6, 4, 35000, 'https://covers.openlibrary.org/b/isbn/9780132350884-L.jpg'),
    (7, 'Design Patterns', 7, 4, 42000, 'https://covers.openlibrary.org/b/isbn/9780201633610-L.jpg'),
    (8, 'Effective Java', 8, 4, 38000, 'https://covers.openlibrary.org/b/isbn/9780134685991-L.jpg'),
    (9, 'The Little Prince', 9, 2, 6000, 'https://covers.openlibrary.org/b/isbn/9780156012195-L.jpg'),
    (10, 'The Alchemist', 10, 6, 8000, 'https://covers.openlibrary.org/b/isbn/9780062315007-L.jpg'),
    (11, 'Sapiens: A Brief History of Humankind', 11, 5, 15000, 'https://covers.openlibrary.org/b/isbn/9780062316097-L.jpg'),
    (12, 'Harry Potter and the Philosopher''s Stone', 12, 3, 13000, 'https://covers.openlibrary.org/b/isbn/9780747532699-L.jpg'),
    (13, 'The Stranger', 13, 2, 7500, 'https://covers.openlibrary.org/b/isbn/9780679720201-L.jpg'),
    (14, 'The Great Gatsby', 14, 2, 6500, 'https://covers.openlibrary.org/b/isbn/9780743273565-L.jpg');

SELECT setval(pg_get_serial_sequence('categories', 'id'), (SELECT MAX(id) FROM categories));
SELECT setval(pg_get_serial_sequence('authors', 'id'), (SELECT MAX(id) FROM authors));
SELECT setval(pg_get_serial_sequence('books', 'id'), (SELECT MAX(id) FROM books));
