package com.cfbenchmarks.obsi.adapter.in.cli;

import com.cfbenchmarks.obsi.adapter.out.source.JacksonSnapshotParser;
import com.cfbenchmarks.obsi.adapter.out.source.LocalFileSnapshotSource;
import com.cfbenchmarks.obsi.application.CalculateObsiUseCase;
import com.cfbenchmarks.obsi.application.port.out.SnapshotParser;
import com.cfbenchmarks.obsi.application.port.out.SnapshotSource;
import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.ObsiResult;
import com.cfbenchmarks.obsi.domain.service.BaselinePedPolicy;
import com.cfbenchmarks.obsi.domain.service.BookScreeningService;
import com.cfbenchmarks.obsi.domain.service.ConsolidationService;
import com.cfbenchmarks.obsi.domain.service.DepthAndIndexService;
import com.cfbenchmarks.obsi.domain.service.PedPolicy;
import com.cfbenchmarks.obsi.domain.service.RegimeBasisPedPolicy;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.PrintStream;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ObsiCli {
    private static final String INDEX_NAME = "OBSI";
    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private final SnapshotSource snapshotSource;
    private final SnapshotParser snapshotParser;

    public ObsiCli(SnapshotSource snapshotSource, SnapshotParser snapshotParser) {
        this.snapshotSource = snapshotSource;
        this.snapshotParser = snapshotParser;
    }

    public static void main(String[] args) {
        ObsiCli cli = new ObsiCli(new LocalFileSnapshotSource(), new JacksonSnapshotParser());
        int exitCode = cli.run(args, System.out, System.err);
        System.exit(exitCode);
    }

    public int run(String[] args, PrintStream out, PrintStream err) {
        try {
            CliArgs parsed = parseArgs(args);
            PedPolicy pedPolicy = parsed.newPed() ? new RegimeBasisPedPolicy() : new BaselinePedPolicy();
            CalculateObsiUseCase useCase = new CalculateObsiUseCase(
                    snapshotSource,
                    snapshotParser,
                    new BookScreeningService(),
                    pedPolicy,
                    new ConsolidationService(),
                    new DepthAndIndexService()
            );
            ObsiResult result = useCase.execute(parsed.snapshotPath());
            out.println(formatSuccess(result));
            return 0;
        } catch (CalculationFailureException e) {
            err.println(formatFailure(e.calculationTime(), e.getMessage()));
            return 1;
        } catch (Exception e) {
            err.println(formatFailure(null, "Unexpected error: " + e.getMessage()));
            return 1;
        }
    }

    private record CliArgs(boolean newPed, String snapshotPath) {
    }

    private static CliArgs parseArgs(String[] args) {
        boolean newPed = false;
        String path = null;
        if (args != null) {
            for (String arg : args) {
                if ("--new-ped".equals(arg)) {
                    newPed = true;
                } else if (arg.startsWith("-")) {
                    throw new CalculationFailureException(null, "Unknown option: " + arg);
                } else if (path == null) {
                    path = arg;
                } else {
                    throw new CalculationFailureException(null, "Expected a single snapshot file path");
                }
            }
        }
        if (path == null || path.isBlank()) {
            throw new CalculationFailureException(null, "Usage: [--new-ped] <snapshot-json-path>");
        }
        return new CliArgs(newPed, path);
    }

    private static String formatSuccess(ObsiResult result) throws JsonProcessingException {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("utilizedDepth", result.utilizedDepth().stripTrailingZeros().toPlainString());
        metadata.put("excludedExchanges", result.excludedExchanges());

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("index", INDEX_NAME);
        root.put("calculationTime", result.calculationTime());
        root.put("status", "published");
        root.put("value", result.value().toPlainString());
        root.put("metadata", metadata);
        return JSON.writeValueAsString(root);
    }

    private static String formatFailure(String calculationTime, String reason) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("index", INDEX_NAME);
        root.put("calculationTime", calculationTime);
        root.put("status", "failed");
        root.put("reason", reason == null || reason.isBlank() ? "Calculation failed" : reason);
        try {
            return JSON.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            return "{\"index\":\"OBSI\",\"calculationTime\":null,\"status\":\"failed\",\"reason\":\"Serialization failure\"}";
        }
    }
}
