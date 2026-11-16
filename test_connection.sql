
DROP TABLE IF EXISTS books;

CREATE TABLE books (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    price DECIMAL(10, 2) NOT NULL
);

INSERT INTO books (title, price)
VALUES ('Clean Code', 120.00)
--RETURNING *; --  return all the  parameters
-- RETURNING id : mean return just id

SELECT id, title, price
FROM books;
