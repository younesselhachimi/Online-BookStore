-- Initial Catalog schema: run once against a new, empty database.
-- Includes all current tables, generated IDs, and uniqueness constraints.
-- To deliberately reset a development database, run reset-dev.sql first.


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
    nationality TEXT
);

-- Enforce the chosen duplicate rule even under concurrent inserts.
-- Unknown birth dates or nationalities do not establish a duplicate.
CREATE UNIQUE INDEX authors_identity_unique
    ON authors (LOWER(BTRIM(name)), birth_date, LOWER(BTRIM(nationality)))
    WHERE birth_date IS NOT NULL
      AND nationality IS NOT NULL
      AND BTRIM(nationality) <> '';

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
-- INSERT INTO authors (name, birth_date, nationality)
-- VALUES ('Ahmed Hassan', DATE '1980-01-01', 'Moroccan')
-- RETURNING id;
