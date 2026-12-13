package com.bookstore.client.view;

import java.util.function.Function;

import javafx.util.StringConverter;

final class NameOnly<T> extends StringConverter<T> {
    private final Function<T, String> name;

    private NameOnly(Function<T, String> name) {
        this.name = name;
    }

    static <T> NameOnly<T> of(Function<T, String> name) {
        return new NameOnly<>(name);
    }

    @Override
    public String toString(T value) {
        return value == null ? "" : name.apply(value);
    }

    @Override
    public T fromString(String text) {
        return null;
    }
}
