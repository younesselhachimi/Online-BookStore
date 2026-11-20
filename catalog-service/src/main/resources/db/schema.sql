-- delete the tables and all their existing data if exist before.
-- Drop books first because it references authors and categories.
DROP TABLE IF EXISTS books;
DROP TABLE IF EXISTS authors;
DROP TABLE IF EXISTS categories;


-- AUTHORS
-- Different authors may have the same name.
CREATE TABLE authors (
    -- PostgreSQL generates a unique 64-bit integer ID.
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- Required: cannot be NULL, empty, or contain only spaces.
    -- removes spaces from both ends.
    name TEXT NOT NULL CHECK (BTRIM(name) <> ''),

    -- Optional date of birth, without a time or timezone.
    -- Maps to LocalDate in Java.
    birth_date DATE,

    -- Optional nationality.
    nationality TEXT,

    -- Optional birthplace.
    -- AuthorService requires it when adding an author whose name already exists.
    -- Birthplace does not guarantee that authors are different people but just an extra info.
    birth_place TEXT
);


-- CATEGORIES
CREATE TABLE categories (
    -- PostgreSQL generates the category ID.
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- Required category name.
    name TEXT NOT NULL CHECK (BTRIM(name) <> '')
);

-- Prevent duplicate category names, ignoring case and surrounding spaces.
-- For example, 'Science' and ' science ' are treated as duplicates.
-- BTRIM removes surrounding spaces; LOWER converts text to lowercase.
CREATE UNIQUE INDEX categories_name_unique
    ON categories (LOWER(BTRIM(name)));


-- BOOKS
CREATE TABLE books (
    -- PostgreSQL generates the book ID.
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    -- Required book title.
    title TEXT NOT NULL CHECK (BTRIM(title) <> ''),

    -- Each book references an existing author.
    author_id BIGINT NOT NULL REFERENCES authors(id),

    -- Each book references an existing category.
    category_id BIGINT NOT NULL REFERENCES categories(id),

    -- Store money as whole centimes to avoid decimal rounding issues.
    -- Example: 12000 centimes = 120.00 currency units.
    -- Zero is allowed; negative prices are rejected.
    price_in_centimes BIGINT NOT NULL
        CHECK (price_in_centimes >= 0),

    -- Optional cover image path or URL.
    cover_reference TEXT
);

-- IDs are generated automatically, so omit them when inserting.
-- RETURNING id gives the generated ID back to the caller.
--
-- Example:
-- INSERT INTO authors (name, birth_place)
-- VALUES ('Ahmed Hassan', 'Rabat')
-- RETURNING id;