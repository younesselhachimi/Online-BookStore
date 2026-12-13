package com.bookstore.client;

import com.bookstore.client.model.BookInput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;

class BookInputTest {
    @Test
    void normalizesTextAllowsFreeBooksAndClearsAnAbsentCover() {
        var input = new BookInput("  Clean   Code  ", 27, 2, 0, "  ");
        assertEquals("Clean Code", input.title());
        assertEquals(27, input.authorId());
        assertEquals(0, input.priceInCentimes());
        assertNull(input.coverReference());
        assertEquals("cover.png", new BookInput("Title", 27, 2, 1, " cover.png ").coverReference());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "\u00a0", "bad\0title"})
    void rejectsMissingBlankAndInvalidTitles(String title) {
        assertThrows(IllegalArgumentException.class, () -> new BookInput(title, 27, 2, 0, null));
    }

    @ParameterizedTest
    @CsvSource({"0,2,0", "-1,2,0", "27,0,0", "27,-1,0", "27,2,-1"})
    void rejectsInvalidIdentifiersAndNegativePrices(long author, long category, long price) {
        assertThrows(IllegalArgumentException.class, () -> new BookInput("Title", author, category, price, null));
    }

    @Test
    void rejectsNulCharactersInCoverReferences() {
        assertThrows(IllegalArgumentException.class, () -> new BookInput("Title", 27, 2, 0, "bad\0cover"));
    }
}
