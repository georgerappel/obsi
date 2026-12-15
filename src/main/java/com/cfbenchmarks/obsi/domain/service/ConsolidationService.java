package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ConsolidatedBook;
import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.ValidBook;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ConsolidationService {

    public ConsolidatedBook consolidateAndUncross(String calculationTime, List<ValidBook> survivingBooks) {
        if (survivingBooks.isEmpty()) {
            throw new CalculationFailureException(calculationTime, "No constituent book survived screening");
        }

        // Normalize keys via stripTrailingZeros so numerically equal BigDecimals (e.g. 100.0 and 100.00) merge.
        Map<BigDecimal, BigDecimal> bidMap = new HashMap<>();
        Map<BigDecimal, BigDecimal> askMap = new HashMap<>();
        for (ValidBook book : survivingBooks) {
            accumulate(bidMap, book.bids());
            accumulate(askMap, book.asks());
        }

        BigDecimal[] bidPrices = bidMap.keySet().toArray(BigDecimal[]::new);
        Arrays.sort(bidPrices, Comparator.reverseOrder());
        BigDecimal[] bidSizes = extractSizes(bidPrices, bidMap);

        BigDecimal[] askPrices = askMap.keySet().toArray(BigDecimal[]::new);
        Arrays.sort(askPrices);
        BigDecimal[] askSizes = extractSizes(askPrices, askMap);

        int bi = 0;
        int ai = 0;
        while (bi < bidPrices.length && ai < askPrices.length
                && bidPrices[bi].compareTo(askPrices[ai]) >= 0) {
            BigDecimal consumed = bidSizes[bi].min(askSizes[ai]);
            bidSizes[bi] = bidSizes[bi].subtract(consumed);
            askSizes[ai] = askSizes[ai].subtract(consumed);
            if (bidSizes[bi].signum() == 0) {
                bi++;
            }
            if (askSizes[ai].signum() == 0) {
                ai++;
            }
        }

        if (bi >= bidPrices.length || ai >= askPrices.length) {
            throw new CalculationFailureException(calculationTime, "Uncrossing exhausted one side of the consolidated book");
        }

        return new ConsolidatedBook(
                Arrays.copyOfRange(bidPrices, bi, bidPrices.length),
                Arrays.copyOfRange(bidSizes, bi, bidSizes.length),
                Arrays.copyOfRange(askPrices, ai, askPrices.length),
                Arrays.copyOfRange(askSizes, ai, askSizes.length)
        );
    }

    private static void accumulate(Map<BigDecimal, BigDecimal> target, List<PriceLevel> levels) {
        for (PriceLevel level : levels) {
            BigDecimal normalizedPrice = normalizeKey(level.price());
            target.merge(normalizedPrice, level.size(), BigDecimal::add);
        }
    }

    private static BigDecimal normalizeKey(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.signum() == 0 ? BigDecimal.ZERO : stripped;
    }

    private static BigDecimal[] extractSizes(BigDecimal[] sortedPrices, Map<BigDecimal, BigDecimal> sizeMap) {
        BigDecimal[] sizes = new BigDecimal[sortedPrices.length];
        for (int i = 0; i < sortedPrices.length; i++) {
            sizes[i] = sizeMap.get(sortedPrices[i]);
        }
        return sizes;
    }
}
