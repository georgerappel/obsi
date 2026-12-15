package com.cfbenchmarks.obsi.application;

import com.cfbenchmarks.obsi.application.port.out.SnapshotParser;
import com.cfbenchmarks.obsi.application.port.out.SnapshotSource;
import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ConsolidatedBook;
import com.cfbenchmarks.obsi.domain.model.ObsiResult;
import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.cfbenchmarks.obsi.domain.service.BookScreeningService;
import com.cfbenchmarks.obsi.domain.service.ConsolidationService;
import com.cfbenchmarks.obsi.domain.service.DepthAndIndexService;
import com.cfbenchmarks.obsi.domain.service.PedPolicy;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Objects;

public final class CalculateObsiUseCase {
    private final SnapshotSource snapshotSource;
    private final SnapshotParser snapshotParser;
    private final BookScreeningService screeningService;
    private final PedPolicy pedPolicy;
    private final ConsolidationService consolidationService;
    private final DepthAndIndexService depthAndIndexService;

    public CalculateObsiUseCase(
            SnapshotSource snapshotSource,
            SnapshotParser snapshotParser,
            BookScreeningService screeningService,
            PedPolicy pedPolicy,
            ConsolidationService consolidationService,
            DepthAndIndexService depthAndIndexService
    ) {
        this.snapshotSource = Objects.requireNonNull(snapshotSource);
        this.snapshotParser = Objects.requireNonNull(snapshotParser);
        this.screeningService = Objects.requireNonNull(screeningService);
        this.pedPolicy = Objects.requireNonNull(pedPolicy);
        this.consolidationService = Objects.requireNonNull(consolidationService);
        this.depthAndIndexService = Objects.requireNonNull(depthAndIndexService);
    }

    public ObsiResult execute(String location) {
        SnapshotInput snapshot;
        try (InputStream stream = snapshotSource.open(location)) {
            snapshot = snapshotParser.parse(stream);
        } catch (IOException e) {
            throw new CalculationFailureException(null, "Unable to load snapshot: " + e.getMessage());
        }

        BookScreeningService.ScreeningOutcome structural = screeningService.screenStructural(snapshot.books());
        if (structural.validBooks().isEmpty()) {
            throw new CalculationFailureException(snapshot.rawCalculationTime(), "No constituent book passed structural screening");
        }

        PedPolicy.PedEvaluation pedEval = pedPolicy.evaluate(snapshot, structural.validBooks());
        List<String> excludedInOrder = screeningService.mergeExcludedInInputOrder(
                snapshot.books(),
                structural.structurallyExcluded(),
                pedEval.excludedExchanges()
        );

        ConsolidatedBook consolidated = consolidationService.consolidateAndUncross(
                snapshot.rawCalculationTime(),
                pedEval.survivingBooks()
        );
        DepthAndIndexService.IndexComputation computed = depthAndIndexService.calculate(
                snapshot.rawCalculationTime(),
                consolidated
        );

        return new ObsiResult(
                snapshot.rawCalculationTime(),
                computed.indexValue(),
                computed.utilizedDepth(),
                excludedInOrder
        );
    }
}
