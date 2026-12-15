package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.model.ValidBook;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BaselinePedPolicy implements PedPolicy {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal BASELINE_LIMIT_PCT = BigDecimal.valueOf(5);

    @Override
    public PedEvaluation evaluate(SnapshotInput snapshot, List<ValidBook> validBooks) {
        return evaluateWithThreshold(validBooks, validBooks.stream().map(ValidBook::midPrice).toList(), BASELINE_LIMIT_PCT);
    }

    static PedEvaluation evaluateWithThreshold(
            List<ValidBook> validBooks,
            List<BigDecimal> effectiveMids,
            BigDecimal thresholdPct
    ) {
        if (validBooks.isEmpty()) {
            return new PedEvaluation(List.of(), Set.of());
        }
        BigDecimal medianMid = BigDecimalMath.median(effectiveMids);
        BigDecimal rhs = thresholdPct.multiply(medianMid);

        List<ValidBook> surviving = new ArrayList<>(validBooks.size());
        Set<String> excluded = new HashSet<>();
        for (int i = 0; i < validBooks.size(); i++) {
            ValidBook book = validBooks.get(i);
            // Cross-multiply 100 * |m - median| > threshold * median to avoid division rounding at exact boundaries.
            BigDecimal lhs = effectiveMids.get(i).subtract(medianMid).abs().multiply(HUNDRED);
            if (lhs.compareTo(rhs) > 0) {
                excluded.add(book.exchange());
            } else {
                surviving.add(book);
            }
        }
        return new PedEvaluation(surviving, excluded);
    }
}
