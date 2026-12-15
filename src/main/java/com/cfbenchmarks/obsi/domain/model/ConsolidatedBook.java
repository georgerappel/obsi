package com.cfbenchmarks.obsi.domain.model;

import java.math.BigDecimal;

public record ConsolidatedBook(
        BigDecimal[] bidPrices,
        BigDecimal[] bidSizes,
        BigDecimal[] askPrices,
        BigDecimal[] askSizes
) {
    public ConsolidatedBook {
        if (bidPrices.length == 0 || askPrices.length == 0) {
            throw new IllegalArgumentException("Consolidated book sides must be non-empty");
        }
        if (bidPrices.length != bidSizes.length || askPrices.length != askSizes.length) {
            throw new IllegalArgumentException("Price and size arrays must have equal length");
        }
    }
}
