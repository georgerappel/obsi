package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.RawExchangeBook;
import com.cfbenchmarks.obsi.domain.model.ValidBook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BookScreeningService {
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public record ScreeningOutcome(List<ValidBook> validBooks, Set<String> structurallyExcluded) {
    }

    public ScreeningOutcome screenStructural(List<RawExchangeBook> rawBooks) {
        List<ValidBook> valid = new ArrayList<>(rawBooks.size());
        Set<String> excluded = new HashSet<>();

        for (RawExchangeBook book : rawBooks) {
            if (!book.structurallyReadable() || book.bids().isEmpty() || book.asks().isEmpty()) {
                excluded.add(book.exchange());
                continue;
            }
            BigDecimal bestBid = maxPrice(book.bids());
            BigDecimal bestAsk = minPrice(book.asks());
            if (bestBid.compareTo(bestAsk) >= 0) {
                excluded.add(book.exchange());
                continue;
            }
            BigDecimal mid = bestBid.add(bestAsk).divide(TWO);
            valid.add(new ValidBook(
                    book.exchange(),
                    bestBid,
                    bestAsk,
                    mid,
                    book.structuralPremiumPct(),
                    book.bids(),
                    book.asks()
            ));
        }
        return new ScreeningOutcome(valid, excluded);
    }

    public List<String> mergeExcludedInInputOrder(
            List<RawExchangeBook> rawBooks,
            Set<String> structurallyExcluded,
            Set<String> pedExcluded
    ) {
        List<String> ordered = new ArrayList<>(structurallyExcluded.size() + pedExcluded.size());
        for (RawExchangeBook book : rawBooks) {
            String exchange = book.exchange();
            if (structurallyExcluded.contains(exchange) || pedExcluded.contains(exchange)) {
                ordered.add(exchange);
            }
        }
        return ordered;
    }

    private static BigDecimal maxPrice(List<PriceLevel> levels) {
        BigDecimal max = levels.getFirst().price();
        for (int i = 1; i < levels.size(); i++) {
            BigDecimal p = levels.get(i).price();
            if (p.compareTo(max) > 0) {
                max = p;
            }
        }
        return max;
    }

    private static BigDecimal minPrice(List<PriceLevel> levels) {
        BigDecimal min = levels.getFirst().price();
        for (int i = 1; i < levels.size(); i++) {
            BigDecimal p = levels.get(i).price();
            if (p.compareTo(min) < 0) {
                min = p;
            }
        }
        return min;
    }
}
