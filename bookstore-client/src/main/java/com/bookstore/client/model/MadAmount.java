package com.bookstore.client.model;

import java.math.BigDecimal;

public final class MadAmount {
    private MadAmount() {
    }

    public static String format(long centimes) {
        return BigDecimal.valueOf(centimes, 2).toPlainString() + " MAD";
    }
}
