package com.cfbenchmarks.obsi.domain.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BigDecimalMath {
    public static final MathContext WORK_MC = new MathContext(42, RoundingMode.HALF_EVEN);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);
    private static final BigDecimal HALVING_THRESHOLD = new BigDecimal("0.01");
    private static final BigDecimal EPSILON = new BigDecimal("1e-42");

    private BigDecimalMath() {
    }

    public static BigDecimal median(List<BigDecimal> values) {
        if (values.isEmpty()) {
            throw new IllegalArgumentException("Cannot compute median of empty list");
        }
        List<BigDecimal> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int n = sorted.size();
        if ((n & 1) == 1) {
            return sorted.get(n / 2);
        }
        return sorted.get(n / 2 - 1).add(sorted.get(n / 2)).divide(TWO);
    }

    /**
     * Range-reduced exponential via repeated halving (|y| <= 0.01) and squaring.
     * Avoids double precision loss near HALF_UP rounding ties.
     */
    public static BigDecimal exp(BigDecimal x, MathContext mc) {
        if (x.signum() == 0) {
            return BigDecimal.ONE;
        }
        BigDecimal y = x;
        int halvings = 0;
        while (y.abs().compareTo(HALVING_THRESHOLD) > 0) {
            y = y.divide(TWO, WORK_MC);
            halvings++;
        }

        BigDecimal sum = BigDecimal.ONE;
        BigDecimal term = BigDecimal.ONE;
        for (int n = 1; term.abs().compareTo(EPSILON) > 0; n++) {
            term = term.multiply(y, WORK_MC).divide(BigDecimal.valueOf(n), WORK_MC);
            sum = sum.add(term, WORK_MC);
        }

        for (int i = 0; i < halvings; i++) {
            sum = sum.multiply(sum, WORK_MC);
        }
        return sum.round(mc);
    }

    /**
     * Computes 1 - exp(-x) for x >= 0 without catastrophic cancellation for tiny x.
     */
    public static BigDecimal oneMinusExpNeg(BigDecimal x, MathContext mc) {
        if (x.signum() < 0) {
            throw new IllegalArgumentException("Expected non-negative argument: " + x);
        }
        if (x.signum() == 0) {
            return BigDecimal.ZERO;
        }
        if (x.compareTo(HALVING_THRESHOLD) <= 0) {
            BigDecimal sum = x;
            BigDecimal term = x;
            for (int n = 2; ; n++) {
                term = term.multiply(x, WORK_MC).negate().divide(BigDecimal.valueOf(n), WORK_MC);
                sum = sum.add(term, WORK_MC);
                if (term.abs().compareTo(sum.abs().multiply(EPSILON, WORK_MC)) <= 0) {
                    break;
                }
            }
            return sum.round(mc);
        }
        return BigDecimal.ONE.subtract(exp(x.negate(), WORK_MC), WORK_MC).round(mc);
    }
}
