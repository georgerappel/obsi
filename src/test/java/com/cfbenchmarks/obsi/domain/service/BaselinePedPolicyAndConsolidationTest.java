package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ConsolidatedBook;
import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.model.ValidBook;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BaselinePedPolicyAndConsolidationTest {
    private final BaselinePedPolicy pedPolicy = new BaselinePedPolicy();
    private final ConsolidationService consolidationService = new ConsolidationService();

    @Test
    void exactFivePercentPassesAndSlightlyAboveFails() {
        // 4 valid books -> sorted mids: [99.0, 100.0, 100.0, 105.0001] -> median = 100.0
        // Wait: with [95.0, 100.0, 100.0, 105.0001], median = 100.0; 95.0 is exact 5% (passes), 105.0001 fails.
        SnapshotInput snapshot = new SnapshotInput("2026-10-27T12:00:00Z", Instant.parse("2026-10-27T12:00:00Z"), List.of(), List.of());
        ValidBook exactFive = book("ExactFive", "94.5", "95.5");   // mid 95.0 -> 5.0%
        ValidBook mid1 = book("Mid1", "99.5", "100.5");             // mid 100.0
        ValidBook mid2 = book("Mid2", "99.5", "100.5");             // mid 100.0
        ValidBook overFive = book("OverFive", "104.5001", "105.5"); // mid 105.00005 -> >5%

        PedPolicy.PedEvaluation eval = pedPolicy.evaluate(snapshot, List.of(exactFive, mid1, mid2, overFive));
        assertEquals(Set.of("OverFive"), eval.excludedExchanges());
        assertEquals(List.of("ExactFive", "Mid1", "Mid2"), eval.survivingBooks().stream().map(ValidBook::exchange).toList());
    }

    @Test
    void mergesEquivalentScaledPricesAndUncrossesAcrossExchanges() {
        ValidBook exA = new ValidBook(
                "ExA", new BigDecimal("101.0"), new BigDecimal("102.0"), new BigDecimal("101.5"), BigDecimal.ZERO,
                List.of(level("101.0", "2.0"), level("100.0", "3.0")),
                List.of(level("102.0", "4.0"))
        );
        ValidBook exB = new ValidBook(
                "ExB", new BigDecimal("99.0"), new BigDecimal("100.50"), new BigDecimal("99.75"), BigDecimal.ZERO,
                List.of(level("100.00", "1.5"), level("99.0", "2.0")),
                List.of(level("100.5", "1.5"), level("101.0", "0.5"), level("102.00", "1.0"))
        );

        ConsolidatedBook book = consolidationService.consolidateAndUncross("2026-10-27T12:00:00Z", List.of(exA, exB));
        // Uncrossing consumes: bid 101.0 (2.0) vs ask 100.5 (1.5) -> ask 100.5 gone, bid 101.0 residual 0.5
        // Then bid 101.0 (0.5) vs ask 101.0 (0.5) -> both gone!
        // Remaining: bids [100.0: 4.5, 99.0: 2.0], asks [102.0: 5.0]
        assertBigDecimalArrayEquals(new String[]{"100", "99"}, book.bidPrices());
        assertBigDecimalArrayEquals(new String[]{"4.5", "2.0"}, book.bidSizes());
        assertBigDecimalArrayEquals(new String[]{"102"}, book.askPrices());
        assertBigDecimalArrayEquals(new String[]{"5.0"}, book.askSizes());
    }

    @Test
    void throwsWhenNoBookSurvivesOrUncrossingExhaustsSide() {
        assertThrows(CalculationFailureException.class,
                () -> consolidationService.consolidateAndUncross("2026-10-27T12:00:00Z", List.of()));

        ValidBook crossedInput = new ValidBook(
                "CrossedInput", new BigDecimal("105.0"), new BigDecimal("100.0"), new BigDecimal("102.5"), BigDecimal.ZERO,
                List.of(level("105.0", "1.0")),
                List.of(level("100.0", "5.0"))
        );
        assertThrows(CalculationFailureException.class,
                () -> consolidationService.consolidateAndUncross("2026-10-27T12:00:00Z", List.of(crossedInput)));
    }

    private static void assertBigDecimalArrayEquals(String[] expected, BigDecimal[] actual) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(0, new BigDecimal(expected[i]).compareTo(actual[i]),
                    "Mismatch at index " + i + ": expected " + expected[i] + " but was " + actual[i]);
        }
    }

    private static ValidBook book(String name, String bid, String ask) {
        BigDecimal b = new BigDecimal(bid);
        BigDecimal a = new BigDecimal(ask);
        return new ValidBook(name, b, a, b.add(a).divide(BigDecimal.valueOf(2)), BigDecimal.ZERO,
                List.of(new PriceLevel(b, BigDecimal.ONE)),
                List.of(new PriceLevel(a, BigDecimal.ONE)));
    }

    private static PriceLevel level(String p, String s) {
        return new PriceLevel(new BigDecimal(p), new BigDecimal(s));
    }
}
