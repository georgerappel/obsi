package com.cfbenchmarks.obsi.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record ValidBook(
        String exchange,
        BigDecimal bestBid,
        BigDecimal bestAsk,
        BigDecimal midPrice,
        BigDecimal structuralPremiumPct,
        List<PriceLevel> bids,
        List<PriceLevel> asks
) {
    public ValidBook {
        Objects.requireNonNull(exchange, "exchange must not be null");
        Objects.requireNonNull(bestBid, "bestBid must not be null");
        Objects.requireNonNull(bestAsk, "bestAsk must not be null");
        Objects.requireNonNull(midPrice, "midPrice must not be null");
        structuralPremiumPct = structuralPremiumPct == null ? BigDecimal.ZERO : structuralPremiumPct;
        bids = List.copyOf(bids);
        asks = List.copyOf(asks);
    }
}
