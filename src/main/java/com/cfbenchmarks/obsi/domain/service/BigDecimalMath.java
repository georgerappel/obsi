package com.cfbenchmarks.obsi.domain.service;

import java.math.BigDecimal;
import java.math.BigInteger;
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

    public static BigDecimal pow(BigDecimal base, BigInteger exponent, MathContext mc) {
        if (exponent.signum() < 0) {
            throw new IllegalArgumentException("Negative exponent not supported: " + exponent);
        }
        BigDecimal result = BigDecimal.ONE;
        BigDecimal factor = base;
        BigInteger e = exponent;
        while (e.signum() > 0) {
            if (e.testBit(0)) {
                result = result.multiply(factor, WORK_MC);
            }
            e = e.shiftRight(1);
            if (e.signum() > 0) {
                factor = factor.multiply(factor, WORK_MC);
            }
        }
        return result.round(mc);
    }
}
