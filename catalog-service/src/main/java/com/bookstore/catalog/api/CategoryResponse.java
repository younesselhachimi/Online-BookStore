package com.bookstore.catalog.api;

import com.bookstore.catalog.model.Category;

public record CategoryResponse(long id, String name) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getName());
    }
}
