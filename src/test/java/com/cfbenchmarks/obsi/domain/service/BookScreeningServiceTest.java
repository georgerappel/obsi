package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.RawExchangeBook;
import com.cfbenchmarks.obsi.domain.model.ValidBook;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BookScreeningServiceTest {
    private final BookScreeningService service = new BookScreeningService();

    @Test
    void detectsBestBidAndAskOnUnsortedLevels() {
        RawExchangeBook unsorted = new RawExchangeBook(
                "ExA",
                true,
                List.of(level("98.0", "2"), level("100.2", "1"), level("99.5", "3")),
                List.of(level("102.0", "2"), level("100.4", "1.5"), level("101.0", "1")),
                BigDecimal.ZERO
        );

        BookScreeningService.ScreeningOutcome outcome = service.screenStructural(List.of(unsorted));
        assertEquals(1, outcome.validBooks().size());
        assertEquals(Set.of(), outcome.structurallyExcluded());

        ValidBook valid = outcome.validBooks().getFirst();
        assertEquals(new BigDecimal("100.2"), valid.bestBid());
        assertEquals(new BigDecimal("100.4"), valid.bestAsk());
        assertEquals(new BigDecimal("100.3"), valid.midPrice());
    }

    @Test
    void excludesCrossedLockedUnreadableAndEmptyBooks() {
        RawExchangeBook locked = new RawExchangeBook(
                "Locked", true,
                List.of(level("100.0", "1")), List.of(level("100.0", "1")), BigDecimal.ZERO
        );
        RawExchangeBook crossed = new RawExchangeBook(
                "Crossed", true,
                List.of(level("100.6", "1")), List.of(level("100.5", "1")), BigDecimal.ZERO
        );
        RawExchangeBook unreadable = new RawExchangeBook(
                "Unreadable", false,
                List.of(level("100.0", "1")), List.of(level("100.5", "1")), BigDecimal.ZERO
        );
        RawExchangeBook emptyAsks = new RawExchangeBook(
                "EmptyAsks", true,
                List.of(level("100.0", "1")), List.of(), BigDecimal.ZERO
        );

        BookScreeningService.ScreeningOutcome outcome =
                service.screenStructural(List.of(locked, crossed, unreadable, emptyAsks));
        assertEquals(0, outcome.validBooks().size());
        assertEquals(Set.of("Locked", "Crossed", "Unreadable", "EmptyAsks"), outcome.structurallyExcluded());
    }

    @Test
    void mergesExcludedExchangesInOriginalInputOrder() {
        List<RawExchangeBook> input = List.of(
                new RawExchangeBook("A", true, List.of(), List.of(), BigDecimal.ZERO),
                new RawExchangeBook("B", true, List.of(), List.of(), BigDecimal.ZERO),
                new RawExchangeBook("C", true, List.of(), List.of(), BigDecimal.ZERO),
                new RawExchangeBook("D", true, List.of(), List.of(), BigDecimal.ZERO)
        );
        List<String> ordered = service.mergeExcludedInInputOrder(
                input, Set.of("C"), Set.of("A", "D")
        );
        assertEquals(List.of("A", "C", "D"), ordered);
    }

    private static PriceLevel level(String price, String size) {
        return new PriceLevel(new BigDecimal(price), new BigDecimal(size));
    }
}
