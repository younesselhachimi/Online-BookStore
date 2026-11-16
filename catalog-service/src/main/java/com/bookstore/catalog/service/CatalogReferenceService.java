package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Author;
import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.AuthorRepository;
import com.bookstore.catalog.repository.CategoryRepository;

import java.util.List;

public class CatalogReferenceService {

    private final AuthorRepository authorRepository;
    private final CategoryRepository categoryRepository;

    public CatalogReferenceService(AuthorRepository authorRepository,
                                   CategoryRepository categoryRepository) {
        this.authorRepository = authorRepository;
        this.categoryRepository = categoryRepository;
    }

    public List<Author> listAuthors() {
        return authorRepository.findAll();
    }

    public List<Category> listCategories() {
        return categoryRepository.findAll();
    }
}