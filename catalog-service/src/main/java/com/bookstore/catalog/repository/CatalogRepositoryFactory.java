package com.bookstore.catalog.repository;

/** Creates a matching family of repositories for one storage backend. */
public interface CatalogRepositoryFactory {

    BookRepository createBookRepository();

    AuthorRepository createAuthorRepository();

    CategoryRepository createCategoryRepository();
}