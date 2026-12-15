package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ConsolidatedBook;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepthAndIndexServiceTest {
    private static final String TS = "2026-10-27T12:00:00Z";
    private final DepthAndIndexService service = new DepthAndIndexService();

    @Test
    void matchesBruteForceUnitStepOracleAcrossFractionalSizesAndDipBeforeMaxCrossing() {
        ConsolidatedBook book = new ConsolidatedBook(
                new BigDecimal[]{
                        new BigDecimal("100.2"), new BigDecimal("100.0"), new BigDecimal("99.9"),
                        new BigDecimal("99.1"), new BigDecimal("99.8"), new BigDecimal("98.5")
                },
                new BigDecimal[]{
                        new BigDecimal("0.4"), new BigDecimal("0.4"), new BigDecimal("1.5"),
                        new BigDecimal("1.0"), new BigDecimal("3.0"), new BigDecimal("4.0")
                },
                new BigDecimal[]{
                        new BigDecimal("100.3"), new BigDecimal("100.4"), new BigDecimal("100.6"),
                        new BigDecimal("101.2"), new BigDecimal("100.7"), new BigDecimal("102.0")
                },
                new BigDecimal[]{
                        new BigDecimal("0.3"), new BigDecimal("0.9"), new BigDecimal("1.2"),
                        new BigDecimal("1.0"), new BigDecimal("3.0"), new BigDecimal("4.0")
                }
        );

        DepthAndIndexService.IndexComputation actual = service.calculate(TS, book);
        DepthAndIndexService.IndexComputation oracle = bruteForceOracle(book);
        assertEquals(oracle.utilizedDepth(), actual.utilizedDepth());
        assertEquals(oracle.indexValue(), actual.indexValue());
    }

    @Test
    void appliesHalfUpRoundingAndHandlesHugeDepthInSubLinearTime() {
        ConsolidatedBook hugeBook = new ConsolidatedBook(
                new BigDecimal[]{new BigDecimal("100.00"), new BigDecimal("98.00")},
                new BigDecimal[]{new BigDecimal("1000000000"), new BigDecimal("1000000000")},
                new BigDecimal[]{new BigDecimal("100.01"), new BigDecimal("102.00")},
                new BigDecimal[]{new BigDecimal("1000000000"), new BigDecimal("1000000000")}
        );

        long startNs = System.nanoTime();
        DepthAndIndexService.IndexComputation result = service.calculate(TS, hugeBook);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals(new BigDecimal("1000000000"), result.utilizedDepth());
        // Mid price on [1 .. 10^9] is constant 100.005 -> HALF_UP rounds to 100.01
        assertEquals(new BigDecimal("100.01"), result.indexValue());
        assertTrue(elapsedMs < 200, "Expected O(K) calculation to finish fast, took " + elapsedMs + " ms");
    }

    @Test
    void remainsNumericallyStableAtExtremeDepthsWithoutCancellation() {
        // v_T = 1e25 with two equal-width plateaus of 5e24 -> step ~ 3.33e-26.
        // Continuous limit weights: first half (1 - e^{-5/3}) / (1 - e^{-10/3}) ~= 0.8411308951.
        // Plateau 1 mid = 100.00, Plateau 2 mid = 100.10 -> weighted mean ~= 100.015887 -> 100.02.
        ConsolidatedBook twoPlateauExtreme = new ConsolidatedBook(
                new BigDecimal[]{new BigDecimal("99.95"), new BigDecimal("99.90"), new BigDecimal("95.00")},
                new BigDecimal[]{new BigDecimal("5000000000000000000000000"), new BigDecimal("5000000000000000000000000"), new BigDecimal("10")},
                new BigDecimal[]{new BigDecimal("100.05"), new BigDecimal("100.30"), new BigDecimal("105.00")},
                new BigDecimal[]{new BigDecimal("5000000000000000000000000"), new BigDecimal("5000000000000000000000000"), new BigDecimal("10")}
        );

        DepthAndIndexService.IndexComputation result = service.calculate(TS, twoPlateauExtreme);
        assertEquals(new BigDecimal("10000000000000000000000000"), result.utilizedDepth());
        assertEquals(new BigDecimal("100.02"), result.indexValue());
    }

    @Test
    void failsWhenDepthIsInsufficientOrNoCutoffCrossingOccurs() {
        ConsolidatedBook shallow = new ConsolidatedBook(
                new BigDecimal[]{new BigDecimal("100.0")},
                new BigDecimal[]{new BigDecimal("1.5")},
                new BigDecimal[]{new BigDecimal("100.2")},
                new BigDecimal[]{new BigDecimal("1.5")}
        );
        assertThrows(CalculationFailureException.class, () -> service.calculate(TS, shallow));

        ConsolidatedBook neverCrosses = new ConsolidatedBook(
                new BigDecimal[]{new BigDecimal("100.0"), new BigDecimal("99.9")},
                new BigDecimal[]{new BigDecimal("3.0"), new BigDecimal("3.0")},
                new BigDecimal[]{new BigDecimal("100.2"), new BigDecimal("100.3")},
                new BigDecimal[]{new BigDecimal("3.0"), new BigDecimal("3.0")}
        );
        assertThrows(CalculationFailureException.class, () -> service.calculate(TS, neverCrosses));
    }

    private static DepthAndIndexService.IndexComputation bruteForceOracle(ConsolidatedBook book) {
        MathContext mc = MathContext.DECIMAL128;
        BigDecimal totalBid = sum(book.bidSizes());
        BigDecimal totalAsk = sum(book.askSizes());
        int maxV = totalBid.min(totalAsk).intValue();

        BigDecimal[] midPv = new BigDecimal[maxV + 1];
        BigDecimal[] midSv = new BigDecimal[maxV + 1];
        for (int v = 1; v <= maxV; v++) {
            BigDecimal ask = pvAt(book.askPrices(), book.askSizes(), BigDecimal.valueOf(v));
            BigDecimal bid = pvAt(book.bidPrices(), book.bidSizes(), BigDecimal.valueOf(v));
            midPv[v] = ask.add(bid).divide(BigDecimal.valueOf(2), mc);
            midSv[v] = ask.divide(midPv[v], mc).subtract(BigDecimal.ONE, mc);
        }

        BigDecimal cutoff = new BigDecimal("0.005");
        int vT = -1;
        for (int v = 1; v < maxV; v++) {
            if (midSv[v].compareTo(cutoff) <= 0 && midSv[v + 1].compareTo(cutoff) > 0) {
                vT = v;
            }
        }
        assertTrue(vT >= 1);

        BigDecimal lambda = BigDecimal.ONE.divide(new BigDecimal("0.3").multiply(BigDecimal.valueOf(vT)), mc);
        BigDecimal nf = BigDecimal.ZERO;
        BigDecimal sum = BigDecimal.ZERO;
        for (int v = 1; v <= vT; v++) {
            BigDecimal w = lambda.multiply(BigDecimalMath.exp(lambda.multiply(BigDecimal.valueOf(v)).negate(), mc), mc);
            nf = nf.add(w, mc);
            sum = sum.add(midPv[v].multiply(w, mc), mc);
        }
        BigDecimal obsi = sum.divide(nf, mc).setScale(2, RoundingMode.HALF_UP);
        return new DepthAndIndexService.IndexComputation(obsi, BigDecimal.valueOf(vT));
    }

    private static BigDecimal pvAt(BigDecimal[] prices, BigDecimal[] sizes, BigDecimal v) {
        BigDecimal cum = BigDecimal.ZERO;
        for (int i = 0; i < prices.length; i++) {
            cum = cum.add(sizes[i]);
            if (cum.compareTo(v) >= 0) {
                return prices[i];
            }
        }
        throw new IllegalStateException();
    }

    private static BigDecimal sum(BigDecimal[] values) {
        BigDecimal s = BigDecimal.ZERO;
        for (BigDecimal v : values) {
            s = s.add(v);
        }
        return s;
    }
}
