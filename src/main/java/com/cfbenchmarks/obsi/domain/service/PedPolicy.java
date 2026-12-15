package com.cfbenchmarks.obsi.domain.service;

import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.model.ValidBook;

import java.util.List;
import java.util.Set;

public interface PedPolicy {
    record PedEvaluation(List<ValidBook> survivingBooks, Set<String> excludedExchanges) {
    }

    PedEvaluation evaluate(SnapshotInput snapshot, List<ValidBook> validBooks);
}
