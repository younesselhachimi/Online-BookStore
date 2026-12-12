package com.bookstore.catalog.model;

public final class Book {

    private final long id;
    private final String title;
    private final Author author;
    private final Category category;
    private final long priceInCentimes;
    private final String coverReference;

    private Book(Builder builder) {
        this.id = builder.id;
        this.title = builder.title;
        this.author = builder.author;
        this.category = builder.category;
        this.priceInCentimes = builder.priceInCentimes;
        this.coverReference = builder.coverReference;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public Author getAuthor() {
        return author;
    }

    public Category getCategory() {
        return category;
    }

    public long getPriceInCentimes() {
        return priceInCentimes;
    }

    public String getCoverReference() {
        return coverReference;
    }

    public static class Builder {

        private Long id;
        private String title;
        private Author author;
        private Category category;
        private Long priceInCentimes;
        private String coverReference;

        public Builder id(long id) {
            this.id = id;
            return this;
        }

        public Builder title(String title) {
            this.title = title;
            return this;
        }

        public Builder author(Author author) {
            this.author = author;
            return this;
        }

        public Builder category(Category category) {
            this.category = category;
            return this;
        }

        public Builder priceInCentimes(long priceInCentimes) {
            this.priceInCentimes = priceInCentimes;
            return this;
        }

        public Builder coverReference(String coverReference) {
            this.coverReference = coverReference;
            return this;
        }

        public Book build() {
            if (id == null) {
                throw new IllegalStateException("Book ID is required");
            }

            validate();

            return new Book(this);
        }

        /**
         * Validates creation data before an ID has been allocated.
         */
        public void validate() {
            if (title == null) {
                throw new IllegalStateException("Book title is required");
            }
            String normalizedTitle = title.replaceAll("(?U)\\s+", " ").strip();
            if (normalizedTitle.isEmpty()) {
                throw new IllegalArgumentException(
                        "Book title must not be blank");
            }

            if (author == null) {
                throw new IllegalStateException(
                        "Book author is required");
            }

            if (category == null) {
                throw new IllegalStateException(
                        "Book category is required");
            }

            if (priceInCentimes == null) {
                throw new IllegalStateException("Book price is required");
            }
            if (priceInCentimes < 0) {
                throw new IllegalArgumentException(
                        "Book price must be zero or greater");
            }
        }

    }
}
