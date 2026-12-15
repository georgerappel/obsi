package com.cfbenchmarks.obsi.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record SnapshotInput(
        String rawCalculationTime,
        Instant calculationTime,
        List<RawExchangeBook> books,
        List<Instant> unlockEvents
) {
    public SnapshotInput {
        Objects.requireNonNull(rawCalculationTime, "rawCalculationTime must not be null");
        Objects.requireNonNull(calculationTime, "calculationTime must not be null");
        books = List.copyOf(Objects.requireNonNull(books, "books must not be null"));
        unlockEvents = unlockEvents == null ? List.of() : List.copyOf(unlockEvents);
    }
}
