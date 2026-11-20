package com.bookstore.catalog.model;

import java.time.LocalDate;

public final class Author {

    private final long id;
    private final String name;
    private final LocalDate birthDate;
    private final String nationality;
    private final String birthPlace;

    private Author(Builder builder) {
        this.id = builder.id;
        this.name = builder.name;
        this.birthDate = builder.birthDate;
        this.nationality = builder.nationality;
        this.birthPlace = builder.birthPlace;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public String getNationality() {
        return nationality;
    }

    public String getBirthPlace() {
        return birthPlace;
    }

    public static class Builder {

        private Long id;
        private String name;
        private LocalDate birthDate;
        private String nationality;
        private String birthPlace;

        public Builder id(long id) {
            this.id = id;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder birthDate(LocalDate birthDate) {
            this.birthDate = birthDate;
            return this;
        }

        public Builder nationality(String nationality) {
            this.nationality = nationality;
            return this;
        }

        public Builder birthPlace(String birthPlace) {
            this.birthPlace = birthPlace;
            return this;
        }

        public void validate() {
            if (name == null || name.isBlank()) {
                throw new IllegalArgumentException("Author name must not be blank");
            }
        }

        public Author build() {
            if (id == null) {
                throw new IllegalStateException("Author ID is required");
            }
            validate();
            return new Author(this);
        }
    }
}
