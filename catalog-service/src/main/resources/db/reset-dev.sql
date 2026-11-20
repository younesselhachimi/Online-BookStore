-- MANUAL DEVELOPMENT RESET ONLY.
-- Deletes all Catalog tables, their records, and their identity sequences.
-- Never run automatically during application startup or against production.
-- After this script succeeds, run schema.sql to recreate empty tables.

-- Drop books first because it references authors and categories.
DROP TABLE IF EXISTS books;
DROP TABLE IF EXISTS authors;
DROP TABLE IF EXISTS categories;
