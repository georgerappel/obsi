# Proposal

## Why

The repository currently holds only the Order Book Snapshot Index (OBSI) methodology specification, product assessment brief, and a single sample fixture without any executable implementation. We need a Java 25 CLI implementing the baseline OBSI calculation alongside a financially grounded `--new-ped` extension that adapts Orderbook Percentage Deviation (PED) limits for weekend/US-holiday liquidity regimes, 48-hour token unlock events, and persistent exchange structural premiums.

## What Changes

- Build a Java 25 Maven CLI project (`pom.xml`, `mvnw`, `./build.sh`, `./run.sh`) structured around Hexagonal Architecture so snapshot ingestion (`SnapshotSource` port) is decoupled from domain calculation and CLI formatting.
- Implement the baseline OBSI calculation pipeline per `obsi-methodology.md`: input validation, book screening, 5% PED check, consolidation and uncrossing, price-volume curve construction, utilized depth $v_T$, and exponentially weighted `OBSI_T` rounded with `HALF_UP` to 2 decimal places.
- Implement the `--new-ped` regime- and basis-adjusted PED policy (Option A), incorporating UTC weekend and US market holiday off-peak limits, 48-hour `unlockEvents` tightening windows, and optional per-exchange `structuralPremiumPct` exclusion.
- Add unit tests, sample-fixture integration tests, and an extrapolated `data/new-ped.json` fixture serving both as the `--new-ped` input sample and a local performance benchmark.
- Deliver required assessment documentation: root `proposal.md` (max 1000 words), `README.md` (max 1000 words, including handoff notes and local performance summary), and `ai-transcript.md`.

## Capabilities

### New Capabilities
- `obsi-calculation`: Stateless snapshot validation, book screening, consolidation/uncrossing, $O(K)$ plateau-based price-volume evaluation, utilized depth $v_T$, and exponentially weighted OBSI index calculation with `BigDecimal` financial precision.
- `adaptive-ped-policy`: `--new-ped` regime- and basis-adjusted PED calculation supporting UTC weekend and US market holiday regimes, 48-hour `unlockEvents` windows, and per-exchange `structuralPremiumPct` adjustments.
- `obsi-cli`: Java 25 CLI entrypoint, `./build.sh` and `./run.sh [--new-ped] <path>` offline execution contract, `SnapshotSource` input port abstraction, and structured `stdout`/`stderr` JSON reporting.

### Modified Capabilities

<!-- None: no existing specs exist in openspec/specs/. -->

## Impact

- **New build & runtime artifacts**: `pom.xml`, `mvnw`, `.mvn/wrapper/*`, `./build.sh`, `./run.sh`, `src/main/java/...`, `src/test/java/...`.
- **Fixtures & documentation**: `data/new-ped.json` (extrapolated benchmark + `--new-ped` fixture), root `proposal.md`, `README.md`, `ai-transcript.md`.
- **Dependencies**: Java 25 runtime, Maven Wrapper, Jackson (`jackson-databind`) for JSON parsing/serialization, and JUnit 5 for deterministic unit/integration tests.
