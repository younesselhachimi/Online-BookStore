package com.bookstore.client.adapter;

import java.math.BigDecimal;

// Object Adapter: implements Target and wraps the BigDecimal Adaptee.
public final class MadPriceAdapter implements CentimePrice {
    private final BigDecimal amountMad;

    public MadPriceAdapter(BigDecimal amountMad) {
        if (amountMad == null || amountMad.signum() < 0) {
            throw new IllegalArgumentException("Price must be zero or positive");
        }
        this.amountMad = amountMad;
    }

    @Override
    public long getCentimes() {
        try {
            return amountMad.movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Price must fit in centimes without rounding", exception);
        }
    }
}
