package com.cfbenchmarks.obsi.domain.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public record ObsiResult(
        String calculationTime,
        BigDecimal value,
        BigDecimal utilizedDepth,
        List<String> excludedExchanges
) {
    public ObsiResult {
        Objects.requireNonNull(calculationTime, "calculationTime must not be null");
        Objects.requireNonNull(value, "value must not be null");
        Objects.requireNonNull(utilizedDepth, "utilizedDepth must not be null");
        excludedExchanges = List.copyOf(Objects.requireNonNull(excludedExchanges, "excludedExchanges must not be null"));
    }
}
