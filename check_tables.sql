SELECT current_database();

SELECT table_name
FROM information_schema.tables
WHERE table_schema = 'public'
  AND table_name IN ('authors', 'categories', 'books')
ORDER BY table_name;