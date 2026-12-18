# Order Book Snapshot Index (OBSI) CLI — Engineering Handoff

## 1. Quickstart (CLI & Offline Execution)

Requires **Java 25**.

```bash
# 1. Build runnable JAR and run all 18 unit & integration tests
./build.sh

# 2. Run baseline OBSI calculation (obsi-methodology.md)
./run.sh data/sample-input.json

# 3. Run adaptive --new-ped calculation (see proposal.md)
./run.sh --new-ped data/new-ped.json
```

`./run.sh` executes `target/obsi-cli.jar`. Successful results print one JSON object; input or calculation failures print one JSON object w/ exit `1`.

## 2. Implemented Pipeline & Architecture

The project follows a **Hexagonal (Ports & Adapters)** layout:

- **Inbound adapter (`adapter.in.cli.ObsiCli`)**: Parses `--new-ped` and snapshot location, selects `PedPolicy`, and enforces `stdout`/`stderr` stream separation.
- **Application (`application.CalculateObsiUseCase`)**: Orchestrates snapshot loading, screening, consolidation, and index computation without filesystem or JSON coupling.
- **Outbound ports (`application.port.out`) & adapters (`adapter.out.source`)**: `SnapshotSource` (`InputStream open(String location)`) and `SnapshotParser` isolate input transport and JSON decoding. `LocalFileSnapshotSource` and `JacksonSnapshotParser` are wired by default; adding S3 or HTTP ingestion requires only a new `SnapshotSource` implementation.
- **Domain models & services (`domain.model`, `domain.service`)**: Immutable Java 25 `record` types and single-purpose services:
  1. `BookScreeningService`: Drops malformed/non-positive `[price, size]` pairs, excludes unreadable, empty-sided, or crossed/locked books (`bestBid >= bestAsk` over unsorted levels), and preserves `books` input order for `excludedExchanges`.
  2. `BaselinePedPolicy` / `RegimeBasisPedPolicy`: Applies either the static `5%` PED limit or the `--new-ped` regime (`1.5%` within 48h `unlockEvents`, `5.0%` on UTC weekends and NYSE-observed US market holidays via `UsMarketHolidayCalendar`, `3.0%` on normal weekdays) with optional `structuralPremiumPct` basis adjustment excluded only during PED screening.
  3. `ConsolidationService`: Aggregates surviving levels by normalized price key (`HashMap`, $O(L)$), sorts distinct levels ($O(K \log K)$), and uncrosses in a single two-index sweep ($O(K)$).
  4. `DepthAndIndexService`: Computes $v_T$ (Eq. 2) and $\mathrm{OBSI}_T$ (Eq. 3) over $O(K)$ constant-price plateaus and finite geometric weight sums, rounded to 2 decimal places (`HALF_UP`).

## 3. Financial Precision & Key Libraries

- **Exact decimal screening & cutoffs**: Prices, sizes, mid-prices, medians, PED boundaries, and `midSV <= 0.005` use `BigDecimal`. Both PED (`100 * |m - med| > limit * med`) and `midSV <= D` (`2 * askPV <= 1.005 * (askPV + bidPV)`) avoid intermediate division rounding via cross-multiplication.
- **Transcendental weighting (`BigDecimalMath`)**: Uses 42-digit working precision (`MathContext.DECIMAL128` output) with argument-halving + Taylor series `exp` and cancellation-free `1 - exp(-x)` so `HALF_UP` rounding stays immune to `double` drift near `.xx5` ties and extreme-depth cancellation.
- **Dependencies**: `jackson-databind` (2.18.3, configured with `JsonNodeFactory.withExactBigDecimals(true)`) for exact decimal JSON parsing; `junit-jupiter` (5.11.4) for testing.

## 4. Assumptions & Production Gaps

- **Stateless single-snapshot scope**: Assumes each invocation receives a self-contained snapshot JSON; multi-snapshot re-entry hysteresis and live exchange feeds are out of scope.
- **Governance & calendar sourcing**: `--new-ped` reads `unlockEvents` and `structuralPremiumPct` from input JSON and computes NYSE holidays in `UsMarketHolidayCalendar`. **Two issues**: (1) calculating holidays in application code is **out of scope** for the index engine, and (2) it adds **unnecessary unit tests**—in production, replace it with a dedicated internal or external calendar library/service alongside a versioned governance store for unlock schedules, basis offsets, and ad-hoc closures.

## 5. Tests

`./build.sh` runs **18 JUnit5 tests** across:
- Domain unit tests: unsorted books, malformed entry discard, crossed/empty books, input-order exclusions, exact 5% PED boundary, multi-exchange uncrossing/exhaustion, `O(K)` plateau equivalence against a brute-force unit-step oracle, `HALF_UP` rounding ties, empty Eq. 2 failure, NYSE holiday shifts, 48h unlock bounds, and `structuralPremiumPct` exclusion.
- Integration tests (`ObsiCliIntegrationTest`): end-to-end verification on `data/sample-input.json` (`value = "100.23"`, `utilizedDepth = "4"`, `excludedExchanges = ["Gamma", "Delta"]`) and a dedicated reproducible `--new-ped` test fixture `src/test/resources/new-ped-it.json` (decoupled from the `data/new-ped.json` benchmark fixture).

## 6. Local Performance Benchmark (`data/new-ped.json`)

`data/new-ped.json` extrapolates the snapshot to **6 exchanges and 10,052 raw price levels** (~134 KB, fixed-seed `20261027` with heavier top-of-book liquidity, exponential decay, log-normal jitter, and occasional deeper walls) during an active 48h unlock window (`1.5%` PED limit, `Epsilon` carrying `+2.2%` `structuralPremiumPct`):

- **Command**: `./run.sh --new-ped data/new-ped.json`
- **Output**: `status = "published"`, `value = "100.35"`, `utilizedDepth = "2903"`, `excludedExchanges = ["Gamma", "Delta"]`
- **Observed local CLI runtime**: **0.25 s total wall-clock** (cold JVM startup + file read + JSON parse + algorithm).
- **In-memory algorithm-only benchmark** (excluding file I/O and JSON parsing, measured via `CalculateObsiUseCase`):
  - `data/sample-input.json` (baseline): **4.673 ms** cold; **0.039 ms** mean (**0.035 ms** p50, **0.091 ms** p99, **25,959 snaps/s** after warmup).
  - `data/new-ped.json` (10,052 levels, `--new-ped`): **12.568 ms** cold; **2.071 ms** mean (**2.029 ms** p50, **2.572 ms** p99, **482.9 snaps/s** after warmup).

## 7. Review with Product Team

The following `--new-ped` decisions were not specified in the Product Manager notes and require sign-off before production:

- **Exact PED thresholds (`1.5%` unlock, `3.0%` weekday)**: The PM requested tighter weekday and "much tighter" unlock limits relative to the `5%` baseline, but did not fix numeric percentages; calibrate against historical XYZ snapshots.
- **US market (NYSE) holidays & timezone cutoffs**: Extending the `5.0%` off-peak regime beyond weekends to NYSE-observed holidays (`America/New_York`) alongside UTC weekends was added beyond the PM's weekend-only notes.
- **Unlock boundary & precedence**: Confirm a hard inclusive cutoff (`[start, start + 48h]`) for the PM's "~48 hours" window and whether active unlocks should override weekends/holidays (`1.5%` over `5.0%`).
- **Structural premium formula & governance**: Confirm multiplicative basis adjustment (`m / (1 + p/100)`), whether negative discounts (`< 0`) are permitted, and the governance cadence for updating `structuralPremiumPct`.
