package com.cfbenchmarks.obsi.adapter.out.source;

import com.cfbenchmarks.obsi.application.port.out.SnapshotParser;
import com.cfbenchmarks.obsi.domain.model.CalculationFailureException;
import com.cfbenchmarks.obsi.domain.model.PriceLevel;
import com.cfbenchmarks.obsi.domain.model.RawExchangeBook;
import com.cfbenchmarks.obsi.domain.model.SnapshotInput;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class JacksonSnapshotParser implements SnapshotParser {
    private static final BigDecimal MIN_PREMIUM_EXCLUSIVE = BigDecimal.valueOf(-100);
    private final ObjectMapper mapper;

    public JacksonSnapshotParser() {
        this.mapper = JsonMapper.builder()
                .nodeFactory(JsonNodeFactory.withExactBigDecimals(true))
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
    }

    @Override
    public SnapshotInput parse(InputStream payload) {
        JsonNode root;
        try {
            root = mapper.readTree(payload);
        } catch (JsonProcessingException e) {
            throw new CalculationFailureException(null, "Malformed JSON input: " + e.getOriginalMessage());
        } catch (IOException e) {
            throw new CalculationFailureException(null, "Failed to read snapshot input: " + e.getMessage());
        }

        if (root == null || !root.isObject()) {
            throw new CalculationFailureException(null, "Snapshot root must be a JSON object");
        }

        JsonNode calcTimeNode = root.get("calculationTime");
        if (calcTimeNode == null || !calcTimeNode.isTextual() || calcTimeNode.asText().isBlank()) {
            throw new CalculationFailureException(null, "Missing or invalid calculationTime");
        }
        String rawCalcTime = calcTimeNode.asText();
        Instant calcTime = parseUtcTimestamp(rawCalcTime, null, "calculationTime");

        JsonNode booksNode = root.get("books");
        if (booksNode == null || !booksNode.isArray()) {
            throw new CalculationFailureException(rawCalcTime, "Missing or non-array books field");
        }

        List<Instant> unlockEvents = parseUnlockEvents(root.get("unlockEvents"), rawCalcTime);

        List<RawExchangeBook> books = new ArrayList<>(booksNode.size());
        Set<String> seenExchanges = new HashSet<>();
        for (JsonNode bookNode : booksNode) {
            if (bookNode == null || !bookNode.isObject()) {
                throw new CalculationFailureException(rawCalcTime, "Each entry in books must be a JSON object");
            }
            JsonNode exNode = bookNode.get("exchange");
            if (exNode == null || !exNode.isTextual() || exNode.asText().isBlank()) {
                throw new CalculationFailureException(rawCalcTime, "Book is missing a non-empty exchange name");
            }
            String exchange = exNode.asText();
            if (!seenExchanges.add(exchange)) {
                throw new CalculationFailureException(rawCalcTime, "Duplicate exchange in books: " + exchange);
            }

            BigDecimal structuralPremiumPct = parseStructuralPremium(bookNode.get("structuralPremiumPct"), rawCalcTime, exchange);

            JsonNode bidsNode = bookNode.get("bids");
            JsonNode asksNode = bookNode.get("asks");
            boolean structurallyReadable = bidsNode != null && bidsNode.isArray() && asksNode != null && asksNode.isArray();

            List<PriceLevel> bids = structurallyReadable ? parseLevels(bidsNode) : List.of();
            List<PriceLevel> asks = structurallyReadable ? parseLevels(asksNode) : List.of();
            books.add(new RawExchangeBook(exchange, structurallyReadable, bids, asks, structuralPremiumPct));
        }

        return new SnapshotInput(rawCalcTime, calcTime, books, unlockEvents);
    }

    private static Instant parseUtcTimestamp(String text, String echoOnError, String fieldName) {
        try {
            OffsetDateTime odt = OffsetDateTime.parse(text);
            if (!ZoneOffset.UTC.equals(odt.getOffset())) {
                throw new CalculationFailureException(echoOnError, fieldName + " must be a UTC ISO-8601 timestamp");
            }
            return odt.toInstant();
        } catch (DateTimeParseException e) {
            throw new CalculationFailureException(echoOnError, "Invalid ISO-8601 UTC timestamp for " + fieldName);
        }
    }

    private static List<Instant> parseUnlockEvents(JsonNode unlockNode, String rawCalcTime) {
        if (unlockNode == null || unlockNode.isNull()) {
            return List.of();
        }
        if (!unlockNode.isArray()) {
            throw new CalculationFailureException(rawCalcTime, "unlockEvents must be an array of ISO-8601 UTC strings");
        }
        List<Instant> events = new ArrayList<>(unlockNode.size());
        for (JsonNode item : unlockNode) {
            if (item == null || !item.isTextual() || item.asText().isBlank()) {
                throw new CalculationFailureException(rawCalcTime, "unlockEvents entries must be non-empty UTC strings");
            }
            events.add(parseUtcTimestamp(item.asText(), rawCalcTime, "unlockEvents[]"));
        }
        return events;
    }

    private static BigDecimal parseStructuralPremium(JsonNode node, String rawCalcTime, String exchange) {
        if (node == null || node.isNull()) {
            return BigDecimal.ZERO;
        }
        if (!node.isNumber()) {
            throw new CalculationFailureException(rawCalcTime, "structuralPremiumPct must be numeric for " + exchange);
        }
        BigDecimal value = node.decimalValue();
        if (value.compareTo(MIN_PREMIUM_EXCLUSIVE) <= 0) {
            throw new CalculationFailureException(rawCalcTime, "structuralPremiumPct must be > -100 for " + exchange);
        }
        return value;
    }

    private static List<PriceLevel> parseLevels(JsonNode arrayNode) {
        List<PriceLevel> levels = new ArrayList<>(arrayNode.size());
        for (JsonNode entry : arrayNode) {
            if (entry == null || !entry.isArray() || entry.size() != 2) {
                continue;
            }
            JsonNode priceNode = entry.get(0);
            JsonNode sizeNode = entry.get(1);
            if (priceNode == null || sizeNode == null || !priceNode.isNumber() || !sizeNode.isNumber()) {
                continue;
            }
            BigDecimal price = priceNode.decimalValue();
            BigDecimal size = sizeNode.decimalValue();
            if (price.signum() > 0 && size.signum() > 0) {
                levels.add(new PriceLevel(price, size));
            }
        }
        return levels;
    }
}
