package com.cfbenchmarks.obsi.adapter.in.cli;

import com.cfbenchmarks.obsi.adapter.out.source.JacksonSnapshotParser;
import com.cfbenchmarks.obsi.adapter.out.source.LocalFileSnapshotSource;
import com.cfbenchmarks.obsi.application.port.out.SnapshotSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JacksonSnapshotParserAndCliTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void supportsPluggableInMemorySnapshotSourceAndDiscardsBadEntries() throws Exception {
        String payload = """
                {
                  "calculationTime": "2026-10-27T12:00:00Z",
                  "books": [
                    {
                      "exchange": "ValidWithNoise",
                      "bids": [[100.0, 2.0], ["bad", 1.0], [99.5, -3.0], [99.0, 2.0]],
                      "asks": [[100.2, 2.0], [100.6, 0], [100.8, 2.0]]
                    },
                    {
                      "exchange": "BadStructure",
                      "bids": {"not": "an array"},
                      "asks": [[100.2, 1.0]]
                    }
                  ]
                }
                """;
        SnapshotSource inMemory = location -> new ByteArrayInputStream(payload.getBytes(StandardCharsets.UTF_8));
        ObsiCli cli = new ObsiCli(inMemory, new JacksonSnapshotParser());

        ByteArrayOutputStream outBuf = new ByteArrayOutputStream();
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        int code = cli.run(new String[]{"memory://snapshot"}, new PrintStream(outBuf), new PrintStream(errBuf));

        assertEquals(0, code);
        assertEquals("", errBuf.toString());
        JsonNode root = JSON.readTree(outBuf.toString());
        assertEquals("published", root.get("status").asText());
        assertEquals("2", root.get("metadata").get("utilizedDepth").asText());
        assertEquals("BadStructure", root.get("metadata").get("excludedExchanges").get(0).asText());
    }

    @Test
    void writesFailureJsonToStderrOnMalformedJsonMissingFileAndInvalidFields() throws Exception {
        ObsiCli cli = new ObsiCli(new LocalFileSnapshotSource(), new JacksonSnapshotParser());

        // Missing file
        ByteArrayOutputStream out1 = new ByteArrayOutputStream();
        ByteArrayOutputStream err1 = new ByteArrayOutputStream();
        assertEquals(1, cli.run(new String[]{"data/does-not-exist.json"}, new PrintStream(out1), new PrintStream(err1)));
        assertEquals("", out1.toString());
        JsonNode fail1 = JSON.readTree(err1.toString());
        assertEquals("failed", fail1.get("status").asText());
        assertTrue(fail1.get("calculationTime").isNull());

        // Valid calculationTime with duplicate exchange -> echoes calculationTime
        String dupPayload = """
                {
                  "calculationTime": "2026-10-27T12:00:00Z",
                  "books": [
                    {"exchange": "Alpha", "bids": [[100, 1]], "asks": [[101, 1]]},
                    {"exchange": "Alpha", "bids": [[100, 1]], "asks": [[101, 1]]}
                  ]
                }
                """;
        ObsiCli memCli = new ObsiCli(
                loc -> new ByteArrayInputStream(dupPayload.getBytes(StandardCharsets.UTF_8)),
                new JacksonSnapshotParser()
        );
        ByteArrayOutputStream out2 = new ByteArrayOutputStream();
        ByteArrayOutputStream err2 = new ByteArrayOutputStream();
        assertEquals(1, memCli.run(new String[]{"mem"}, new PrintStream(out2), new PrintStream(err2)));
        assertEquals("", out2.toString());
        JsonNode fail2 = JSON.readTree(err2.toString());
        assertEquals("failed", fail2.get("status").asText());
        assertEquals("2026-10-27T12:00:00Z", fail2.get("calculationTime").asText());

        // Non-UTC timestamp -> calculationTime null
        String nonUtc = """
                {
                  "calculationTime": "2026-10-27T12:00:00+02:00",
                  "books": []
                }
                """;
        ObsiCli nonUtcCli = new ObsiCli(
                loc -> new ByteArrayInputStream(nonUtc.getBytes(StandardCharsets.UTF_8)),
                new JacksonSnapshotParser()
        );
        ByteArrayOutputStream out3 = new ByteArrayOutputStream();
        ByteArrayOutputStream err3 = new ByteArrayOutputStream();
        assertEquals(1, nonUtcCli.run(new String[]{"mem"}, new PrintStream(out3), new PrintStream(err3)));
        assertEquals("", out3.toString());
        assertTrue(JSON.readTree(err3.toString()).get("calculationTime").isNull());
    }
}
