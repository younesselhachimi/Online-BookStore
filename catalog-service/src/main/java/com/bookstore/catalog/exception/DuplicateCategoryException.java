package com.bookstore.catalog.exception;

public final class DuplicateCategoryException extends IllegalArgumentException {
    public DuplicateCategoryException() { super("Category name already exists"); }
}
