package com.bookstore.client;

import com.bookstore.client.adapter.CentimePrice;
import com.bookstore.client.adapter.MadPriceAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class MadPriceAdapterTest {
    @ParameterizedTest
    @CsvSource({"249.90,24990", "0.01,1", "0,0", "10.500,1050", "92233720368547758.07,9223372036854775807"})
    void convertsExactlyThroughTheTargetInterface(String mad, long expected) {
        CentimePrice price = new MadPriceAdapter(new BigDecimal(mad));
        assertEquals(expected, price.getCentimes());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0.001", "92233720368547758.08"})
    void rejectsNegativePricesFractionalCentimesAndOverflow(String mad) {
        assertThrows(IllegalArgumentException.class, () -> new MadPriceAdapter(new BigDecimal(mad)).getCentimes());
    }

    @Test
    void rejectsMissingAmounts() {
        assertThrows(IllegalArgumentException.class, () -> new MadPriceAdapter(null));
    }
}
