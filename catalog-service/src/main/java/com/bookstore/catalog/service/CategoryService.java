package com.bookstore.catalog.service;

import com.bookstore.catalog.model.Category;
import com.bookstore.catalog.repository.CategoryRepository;

import java.util.List;

public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public Category addCategory(String name) {
        if (name == null || name.isBlank() || name.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("Category name must be valid and not blank");
        }
        return categoryRepository.add(name.strip());
    }

    public List<Category> listCategories() {
        return categoryRepository.findAll();
    }
}
