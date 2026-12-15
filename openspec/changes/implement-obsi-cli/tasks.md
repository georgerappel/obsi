# Tasks

## 1. Java 25 Maven Project & Hexagonal Scaffolding

- [ ] 1.1 Create `pom.xml` (Java 25, Jackson Databind, JUnit 5, Maven Shade/Assembly plugin for runnable JAR) and Maven Wrapper (`mvnw`, `.mvn/wrapper/*`), and verify `./mvnw -version` resolves Java 25.
- [ ] 1.2 Create executable `./build.sh` and `./run.sh` scripts at repository root (handling Java 25 detection/PATH and forwarding `--new-ped` + path args), and verify `./build.sh` compiles an empty/entrypoint skeleton offline.

## 2. Domain Models, Screening & Baseline OBSI Calculation

- [ ] 2.1 Implement immutable domain models (`SnapshotInput`, `ExchangeBook`, `PriceLevel`, `ConsolidatedBook`, `ObsiResult`, `CalculationFailureException`) and `BookScreeningService` (entry positivity/numeric filtering, unsorted best bid/ask detection, structural checks, input-order `excludedExchanges`), verified by unit tests covering unsorted books, malformed entries, crossed books, and empty sides.
- [ ] 2.2 Implement `BaselinePedPolicy` (odd/even median, exact 5% boundary pass, >5% exclusion, zero-survivors failure) and `ConsolidationService` (`O(L + K log K)` `HashMap` merge + sorted array uncrossing in `O(K)`), verified by unit tests covering exact 5% boundaries, multi-exchange uncrossing, and side exhaustion failures.
- [ ] 2.3 Implement `DepthAndIndexService` (`O(K)` plateau-based `v_T` search, `DECIMAL128` range-reduced `BigDecimal` `exp`, `O(K)` geometric series weighted mean, Java `HALF_UP` 2-decimal rounding), verified by unit tests comparing `O(K)` plateau calculation against a brute-force reference oracle, `HALF_UP` rounding ties, and empty Eq. 2 depth failures.

## 3. Adaptive PED Policy (`--new-ped`) & US Holiday Calendar

- [ ] 3.1 Implement `UsMarketHolidayCalendar` covering NYSE-observed US holidays (including weekend Friday/Monday shifts and Good Friday) and `RegimeBasisPedPolicy` (1.5% active 48h `unlockEvents`, 5.0% UTC weekend / US holiday, 3.0% normal weekday, plus optional `structuralPremiumPct` adjustment), verified by unit tests covering holidays, weekend shifts, 48h boundaries, invalid `unlockEvents`/`structuralPremiumPct`, and backwards compatibility.
- [ ] 3.2 Author root `proposal.md` (max 1000 words) comparing Option A (Regime- & Basis-Adjusted PED with US holidays) against Option B (Snapshot-Endogenous PED), documenting schema additions, referencing the architecture diagram in `docs/`, and verifying word count (`wc -w <= 1000`).

## 4. Input Ports, CLI Adapter & Sample/Benchmark Fixtures

- [ ] 4.1 Implement `SnapshotSource` outbound port, `LocalFileSnapshotSource` + `JacksonSnapshotParser` adapters (strict top-level validation vs per-entry discard), `CalculateObsiUseCase`, and `ObsiCli` (`stdout` success JSON, `stderr` failure JSON + non-zero exit), verified by unit tests for malformed JSON, missing files, and stream separation.
- [ ] 4.2 Generate extrapolated `data/new-ped.json` fixture (thousands of levels, deep volumes, `unlockEvents`, and `structuralPremiumPct` exchanges) and add end-to-end integration tests running against both `data/sample-input.json` and `data/new-ped.json`, verifying expected outputs and sub-second benchmark timing.

## 5. Final Verification & Handoff Documentation

- [ ] 5.1 Run `./build.sh`, `./run.sh data/sample-input.json`, and `./run.sh --new-ped data/new-ped.json`, confirming clean `stdout`/`stderr` JSON outputs, exit code 0, and local performance measurements on `data/new-ped.json`.
- [ ] 5.2 Write `README.md` (max 1000 words) with CLI usage, architecture/precision/complexity notes, test summary, production gaps, and `data/new-ped.json` performance results, plus complete `ai-transcript.md`, and verify `wc -w README.md <= 1000`.
