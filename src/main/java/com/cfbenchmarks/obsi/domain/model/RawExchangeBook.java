package com.cfbenchmarks.obsi.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record RawExchangeBook(
        String exchange,
        boolean structurallyReadable,
        List<PriceLevel> bids,
        List<PriceLevel> asks,
        BigDecimal structuralPremiumPct
) {
    public RawExchangeBook {
        Objects.requireNonNull(exchange, "exchange must not be null");
        bids = bids == null ? List.of() : List.copyOf(bids);
        asks = asks == null ? List.of() : List.copyOf(asks);
        structuralPremiumPct = structuralPremiumPct == null ? BigDecimal.ZERO : structuralPremiumPct;
    }
}
