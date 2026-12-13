package com.bookstore.client.model;

import java.util.List;

public record AuthorCreationResponse(AuthorResponse createdAuthor, AuthorResponse reusedAuthor,
                                     List<AuthorResponse> matches) {
    public AuthorCreationResponse {
        if (matches == null) throw new IllegalArgumentException("Missing author matches");
        matches = List.copyOf(matches);
        int outcomes = (createdAuthor == null ? 0 : 1) + (reusedAuthor == null ? 0 : 1)
                + (matches.isEmpty() ? 0 : 1);
        if (outcomes != 1) throw new IllegalArgumentException("Invalid author creation outcome");
    }

    public AuthorResponse selectedAuthor() { return createdAuthor != null ? createdAuthor : reusedAuthor; }
}
