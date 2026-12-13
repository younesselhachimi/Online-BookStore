package com.bookstore.client.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CoverLocationTest {
    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:8080/book.png", "https://example.com/book.png"})
    void supportsPublicWebImages(String reference) {
        assertEquals(reference, CoverView.resolveLocation(reference));
    }

    @ParameterizedTest
    @ValueSource(strings = {"file:///C:/private/book.png", "jar:file:/app.jar!/cover.png", "javascript:alert(1)",
            "https://user:password@example.com/cover.png", "//example.com/cover.png", "covers/missing.png",
            "covers/missing.png?example=1", "covers/missing.png#example"})
    void rejectsUnsupportedAddressesAndMissingResources(String reference) {
        assertNull(CoverView.resolveLocation(reference));
    }

    @Test
    void resolvesPackagedResourcesWithAndWithoutALeadingSlash() {
        String first = CoverView.resolveLocation("covers/location-test.txt");
        assertNotNull(first);
        assertEquals(first, CoverView.resolveLocation("/covers/location-test.txt"));
    }

    @Test
    void malformedReferencesCanTriggerTheViewsFallback() {
        assertThrows(IllegalArgumentException.class, () -> CoverView.resolveLocation("bad cover%"));
    }
}
