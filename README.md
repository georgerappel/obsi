# Order Book Snapshot Index (OBSI) CLI — Engineering Handoff

## 1. Quickstart (CLI & Offline Execution)

Requires **Java 25** (`./build.sh` and `./run.sh` check `JAVA_HOME`, `PATH`, and macOS OpenJDK 25 locations automatically).

```bash
# 1. Build runnable uber-JAR and run all 17 unit & integration tests
./build.sh

# 2. Run baseline OBSI calculation (obsi-methodology.md)
./run.sh data/sample-input.json

# 3. Run adaptive --new-ped calculation (see proposal.md)
./run.sh --new-ped data/new-ped.json
```

`./run.sh` executes `target/obsi-cli.jar` directly with zero network access or Maven startup overhead. Successful results print one JSON object to `stdout` (exit `0`); input or calculation failures print one JSON object to `stderr` with `stdout` empty (exit `1`).

## 2. Implemented Pipeline & Architecture

The project follows a **Hexagonal (Ports & Adapters)** layout under `com.cfbenchmarks.obsi`:

- **Inbound adapter (`adapter.in.cli.ObsiCli`)**: Parses `--new-ped` and snapshot location, selects `PedPolicy`, and enforces `stdout`/`stderr` stream separation.
- **Application (`application.CalculateObsiUseCase`)**: Orchestrates snapshot loading, screening, consolidation, and index computation without filesystem or JSON coupling.
- **Outbound ports (`application.port.out`) & adapters (`adapter.out.source`)**: `SnapshotSource` (`InputStream open(String location)`) and `SnapshotParser` isolate input transport and JSON decoding. `LocalFileSnapshotSource` and `JacksonSnapshotParser` are wired by default; adding S3 or HTTP ingestion requires only a new `SnapshotSource` implementation.
- **Domain models & services (`domain.model`, `domain.service`)**: Immutable Java 25 `record` types (`SnapshotInput`, `RawExchangeBook`, `ValidBook`, `ConsolidatedBook`, `ObsiResult`) and single-purpose services:
  1. `BookScreeningService`: Drops malformed/non-positive `[price, size]` pairs, excludes unreadable, empty-sided, or crossed/locked books (`bestBid >= bestAsk` over unsorted levels), and preserves `books` input order for `excludedExchanges`.
  2. `BaselinePedPolicy` / `RegimeBasisPedPolicy`: Applies either the static `5%` PED limit or the `--new-ped` regime (`1.5%` within 48h `unlockEvents`, `5.0%` on UTC weekends and NYSE-observed US market holidays via `UsMarketHolidayCalendar`, `3.0%` on normal weekdays) with optional `structuralPremiumPct` basis adjustment excluded only during PED screening.
  3. `ConsolidationService`: Aggregates surviving levels by normalized price key (`HashMap`, $O(L)$), sorts distinct levels ($O(K \log K)$), and uncrosses in a single two-index sweep ($O(K)$).
  4. `DepthAndIndexService`: Computes $v_T$ (Eq. 2) and $\mathrm{OBSI}_T$ (Eq. 3) over $O(K)$ constant-price plateaus and finite geometric weight sums, rounded to 2 decimal places (`HALF_UP`).

## 3. Financial Precision & Key Libraries

- **Exact decimal screening & cutoffs**: Prices, sizes, mid-prices, medians, PED boundaries, and `midSV <= 0.005` use `BigDecimal`. Both PED (`100 * |m - med| > limit * med`) and `midSV <= D` (`2 * askPV <= 1.005 * (askPV + bidPV)`) avoid intermediate division rounding via cross-multiplication.
- **Transcendental weighting (`BigDecimalMath`)**: Uses 42-digit working precision (`MathContext.DECIMAL128` output) with argument-halving + Taylor series `exp` and binary exponentiation so `HALF_UP` rounding stays immune to `double` drift near `.xx5` ties.
- **Dependencies**: `jackson-databind` (2.18.3, configured with `JsonNodeFactory.withExactBigDecimals(true)`) for exact decimal JSON parsing; `junit-jupiter` (5.11.4) for testing.

## 4. Assumptions & Production Gaps

- **Stateless single-snapshot scope**: Assumes each invocation receives a self-contained snapshot JSON; multi-snapshot re-entry hysteresis and live exchange feeds are out of scope.
- **Governance & calendar sourcing**: `--new-ped` reads `unlockEvents` and `structuralPremiumPct` from input JSON and derives US holidays algorithmically (`UsMarketHolidayCalendar`). Production deployment should source unlock schedules, exchange basis parameters, and ad-hoc NYSE closures (e.g., national days of mourning) from a versioned governance store via `SnapshotSource` / dedicated ports.
- **Transport adapters**: Only `LocalFileSnapshotSource` is implemented; S3/HTTP adapters would add retry, timeout, and auth handling.

## 5. Tests

`./build.sh` runs **17 deterministic JUnit 5 tests** across 6 test suites:
- Domain unit tests: unsorted books, malformed entry discard, crossed/empty books, input-order exclusions, exact 5% PED boundary, multi-exchange uncrossing/exhaustion, `O(K)` plateau equivalence against a brute-force unit-step oracle, `HALF_UP` rounding ties, empty Eq. 2 failure, NYSE holiday shifts, 48h unlock bounds, and `structuralPremiumPct` exclusion.
- Integration tests (`ObsiCliIntegrationTest`): end-to-end verification on `data/sample-input.json` (`value = "100.23"`, `utilizedDepth = "4"`, `excludedExchanges = ["Gamma", "Delta"]`) and `data/new-ped.json`.

## 6. Local Performance Benchmark (`data/new-ped.json`)

`data/new-ped.json` extrapolates the snapshot to **6 exchanges and 10,052 raw price levels** (~162 KB) during an active 48h unlock window (`1.5%` PED limit, `Epsilon` carrying `+2.2%` `structuralPremiumPct`):

- **Command**: `./run.sh --new-ped data/new-ped.json`
- **Output**: `status = "published"`, `value = "100.83"`, `utilizedDepth = "676"`, `excludedExchanges = ["Gamma", "Delta"]`
- **Observed local runtime**: **0.228 s total wall-clock** (cold JVM startup + JSON parse + consolidation + $O(K)$ plateau index calculation); in-JVM `ObsiCliIntegrationTest` (both sample and extrapolated fixtures) completed in **0.186 s**.
