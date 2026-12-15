package com.cfbenchmarks.obsi.adapter.in.cli;

import com.cfbenchmarks.obsi.adapter.out.source.JacksonSnapshotParser;
import com.cfbenchmarks.obsi.adapter.out.source.LocalFileSnapshotSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObsiCliIntegrationTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void calculatesExactSampleInputBaseline() throws Exception {
        ObsiCli cli = new ObsiCli(new LocalFileSnapshotSource(), new JacksonSnapshotParser());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        int code = cli.run(new String[]{"data/sample-input.json"}, new PrintStream(out), new PrintStream(err));

        assertEquals(0, code);
        assertEquals("", err.toString());
        JsonNode root = JSON.readTree(out.toString());
        assertEquals("OBSI", root.get("index").asText());
        assertEquals("2026-10-27T12:00:00Z", root.get("calculationTime").asText());
        assertEquals("published", root.get("status").asText());
        assertEquals("100.23", root.get("value").asText());
        assertEquals("4", root.get("metadata").get("utilizedDepth").asText());
        assertEquals(
                List.of("Gamma", "Delta"),
                List.of(
                        root.get("metadata").get("excludedExchanges").get(0).asText(),
                        root.get("metadata").get("excludedExchanges").get(1).asText()
                )
        );
    }

    @Test
    void calculatesExtrapolatedNewPedFixtureWithinPerformanceBudget() throws Exception {
        ObsiCli cli = new ObsiCli(new LocalFileSnapshotSource(), new JacksonSnapshotParser());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();

        long startNs = System.nanoTime();
        int code = cli.run(new String[]{"--new-ped", "data/new-ped.json"}, new PrintStream(out), new PrintStream(err));
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000;

        assertEquals(0, code);
        assertEquals("", err.toString());
        JsonNode root = JSON.readTree(out.toString());
        assertEquals("OBSI", root.get("index").asText());
        assertEquals("2026-10-27T18:00:00Z", root.get("calculationTime").asText());
        assertEquals("published", root.get("status").asText());
        assertEquals(
                List.of("Gamma", "Delta"),
                List.of(
                        root.get("metadata").get("excludedExchanges").get(0).asText(),
                        root.get("metadata").get("excludedExchanges").get(1).asText()
                )
        );
        assertTrue(root.get("metadata").get("utilizedDepth").asInt() > 100);
        assertTrue(elapsedMs < 1000, "Expected --new-ped on extrapolated data to run under 1s, took " + elapsedMs + " ms");
    }
}
