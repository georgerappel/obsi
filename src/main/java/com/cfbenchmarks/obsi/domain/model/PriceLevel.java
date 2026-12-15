package com.cfbenchmarks.obsi.domain.model;

import java.math.BigDecimal;
import java.util.Objects;

public record PriceLevel(BigDecimal price, BigDecimal size) {
    public PriceLevel {
        Objects.requireNonNull(price, "price must not be null");
        Objects.requireNonNull(size, "size must not be null");
        if (price.signum() <= 0 || size.signum() <= 0) {
            throw new IllegalArgumentException("price and size must be strictly positive");
        }
    }
}
