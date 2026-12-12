package com.bookstore.catalog.repository.postgres;

import com.bookstore.catalog.config.DatabaseConnection;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.BookRepository;
import com.bookstore.catalog.repository.CatalogRepositoryFactory;
import com.bookstore.catalog.repository.CategoryRepository;

public class PostgresCatalogRepositoryFactory implements CatalogRepositoryFactory {

    private final DatabaseConnection database;

    public PostgresCatalogRepositoryFactory(DatabaseConnection database) {
        this.database = database;
    }

    @Override
    public BookRepository createBookRepository() {
        return new PostgresBookRepository(database);
    }

    @Override
    public AuthorRepository createAuthorRepository() {
        return new PostgresAuthorRepository(database);
    }

    @Override
    public CategoryRepository createCategoryRepository() {
        return new PostgresCategoryRepository(database);
    }
}
