# Design

## Context

See [proposal.md](proposal.md) for motivation and scope. The workspace starts from `obsi-methodology.md`, the assessment specification PDF, and `data/sample-input.json`. The host environment has OpenJDK 25 installed (`/opt/homebrew/opt/openjdk@25`).

Key constraints:
- Java 25, Maven Wrapper (`mvnw`), `./build.sh`, and `./run.sh [--new-ped] <path>` running offline after build.
- Exact financial arithmetic and deterministic output (`BigDecimal`, `HALF_UP` to 2 decimals).
- Clean Hexagonal separation of CLI/file adapters from domain logic, with data structures efficient enough for large order books.

## Goals / Non-Goals

**Goals:**
- Hexagonal architecture (`domain`, `application`, `adapter.in.cli`, `adapter.out.source`) with immutable domain models and small, single-purpose services.
- Sub-linear-in-volume (`O(L + K log K)` consolidation, `O(K)` uncrossing, `O(K)` plateau-based curve & geometric-series index evaluation) so deep order books do not degrade to `O(TotalVolume / s)`.
- Zero binary floating-point drift on screening, uncrossing, and cutoff comparisons.
- Clear, deterministic Option A `--new-ped` policy covering UTC weekends, US NYSE market holidays, 48-hour `unlockEvents`, and optional `structuralPremiumPct`.

**Non-Goals:**
- Implementing live S3 or HTTP `SnapshotSource` clients (only the port abstraction and local file adapter are built now).
- Multi-snapshot statefulness, exchange re-entry hysteresis, or live market-data feeds.

## Decisions

### 1. Hexagonal Package Layout & Input Abstraction
- **`domain.model`**: Immutable Java 25 records (`SnapshotInput`, `ExchangeBook`, `PriceLevel`, `ConsolidatedBook`, `ObsiResult`, `PedRegime`, `CalculationFailureException`).
- **`domain.service`**:
  - `BookScreeningService`: Entry validation, structural screening, and input-order preservation of excluded exchanges.
  - `PedPolicy` (interface) with `BaselinePedPolicy` (`5%`) and `RegimeBasisPedPolicy` (`--new-ped`).
  - `UsMarketHolidayCalendar`: Pure `java.time` NYSE-observed holiday rules (New Year's Day, MLK Jr. Day, Presidents' Day, Good Friday using Butcher's Easter algorithm, Memorial Day, Juneteenth, Independence Day, Labor Day, Thanksgiving, Christmas — including Friday/Monday weekend observance shifts).
  - `ConsolidationService`: Aggregates surviving levels and uncrosses.
  - `DepthAndIndexService`: Computes $v_T$ and $\mathrm{OBSI}_T$.
- **`application`**: `CalculateObsiUseCase` orchestrating `SnapshotSource` loading -> screening -> consolidation -> depth/index calculation.
- **`adapter.out.source`**: `SnapshotSource` port (`InputStream` / `byte[]` / `SnapshotPayload` by `URI`/location) + `LocalFileSnapshotSource` adapter (+ JSON parser adapter `JacksonSnapshotParser`). Future `S3SnapshotSource` or `HttpSnapshotSource` only implements `SnapshotSource`.
- **`adapter.in.cli`**: `ObsiCli` parsing `--new-ped` and `<path>`, writing single JSON objects to `System.out` or `System.err`, and returning exit codes.

Architecture diagram source is maintained in [docs/architecture.mmd](../../../docs/architecture.mmd) (for manual image export into `docs/` and embedding in root `proposal.md`).

*Alternative considered*: Flat procedural pipeline reading `Path` directly inside services. Rejected because it couples filesystem/Jackson types to financial logic and makes future S3/HTTP ingestion invasive.

### 2. Algorithmic Complexity for Large Snapshots (`O(L + K log K)` + `O(K)`)
- **Aggregation & Sorting**: Merge surviving levels across exchanges using `HashMap<BigDecimal, BigDecimal>` (`O(L)` total across `L` raw levels), then sort the `K` distinct price keys once (`O(K log K)`) into contiguous primitive/record arrays (`bids` descending, `asks` ascending).
- **Uncrossing**: Two-index linear sweep over the sorted arrays (`O(K)`), adjusting residual sizes in place on working arrays without `TreeMap` rebalancing overhead.
- **Plateau-based Price-Volume & Exponential Sum (`O(K)` instead of `O(V / s)`)**:
  - Between consecutive cumulative-volume breakpoints across the consolidated ask and bid arrays, `askPV(v)` and `bidPV(v)` are constant, so `midPV(v)` and `midSV(v)` are constant across every integer multiple $v = i \cdot s$ in that plateau.
  - **Utilized depth $v_T$**: Walk the two-pointer breakpoints across cumulative ask and bid volumes (`O(K)`). At each plateau $[v_{\text{low}}, v_{\text{high}}]$, find the largest integer $k = \lfloor v_{\text{high}} / s \rfloor$ (where $k \cdot s \ge v_{\text{low}}$ and $k \cdot s$ is strictly within the next plateau boundary). Compare $\operatorname{midSV}_T(k \cdot s) \le D$ against the next plateau's $\operatorname{midSV}_T((k+1) \cdot s) > D$ (also checking the interior of a plateau if a single integer step spans a boundary). Wait: if `v_i` and `v_{i+1}` are in the *same* plateau, `midSV(v_i) == midSV(v_{i+1})`, so a threshold crossing can *only* happen at the last integer multiple inside a plateau where `v_{i+1}` lands in a higher plateau! Checking only those plateau exit points guarantees exact equivalence to Eq. 2 in `O(K)` time regardless of volume magnitude.
  - **Exponential sum (`Eq. 3`)**: Over a constant `midPV` plateau covering integer indices $i \in [a, b]$, let $r = e^{-\lambda s}$. Then $\sum_{i=a}^{b} \lambda r^i = \lambda r^a \frac{1 - r^{b - a + 1}}{1 - r}$ (falling back to $(b - a + 1)\lambda r^a$ or `expm1` formulation if $1 - r$ is tiny). This computes `NF` and `OBSI_T` in `O(K)` rather than `O(v_T / s)`.

*Alternative considered*: Stepping $v = s, 2s, \dots, v_T$ in a loop. Rejected because large institutional order books (e.g., millions of XYZ in `data/new-ped.json`) would make $O(V/s)$ slow and memory/CPU bound.

### 3. Financial Precision Strategy
- All prices, sizes, mid-prices, medians, PED %, `structuralPremiumPct`, `midPV`, `midSV`, and `D = 0.005` comparisons use `BigDecimal` (`DECIMAL128` 34-digit precision for divisions like `midPV / askPV` and `PED`, exact arithmetic for addition/subtraction/multiplication).
- To avoid losing precision near `.xx5` rounding boundaries in `exp(-lambda * v)` while keeping dependencies minimal, implement a compact range-reduced `BigDecimal` `exp(BigDecimal, MathContext.DECIMAL128)` helper (cross-checked in unit tests against `Math.exp` and series expansion).
- Final index value rounds via `setScale(2, RoundingMode.HALF_UP)` and formats `utilizedDepth` cleanly (`stripTrailingZeros().toPlainString()`).

### 4. JSON & Testing Stack
- **Jackson (`jackson-databind`)**: Lightweight, standard, deterministic `BigDecimal` deserialization (`DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS` + strict duplicate/numeric checks via `JsonNode` traversal so malformed entries in one book discard the entry or book cleanly while top-level errors fail fast).
- **JUnit 5**: Unit tests for math edge cases (even/odd medians, exact 5% PED boundary, unsorted book levels, uncrossing exhaustion, empty Eq. 2 set, `HALF_UP` ties, US holidays including Good Friday & observed weekend shifts, 48h unlock boundaries, `O(K)` plateau equivalence against brute-force reference oracle) + integration tests on `data/sample-input.json` and `data/new-ped.json`.
- **Benchmark Fixture (`data/new-ped.json`)**: Extrapolated multi-exchange snapshot (thousands of price levels and deep cumulative volumes, plus `unlockEvents` and `structuralPremiumPct`) to validate `--new-ped` behavior and measure sub-second performance locally.

## Risks / Trade-offs

- **Plateau geometric series numerical stability** -> Use `MathContext.DECIMAL128` (34 digits) and `expm1`/Taylor fallback when $\lambda s < 10^{-12}$; verify with a property/equivalence test comparing `O(K)` plateau math against naive step-by-step summation on moderate-depth test cases.
- **US market holiday edge cases across years** -> Encode exact NYSE observance rules (Saturday -> Friday, Sunday -> Monday, plus Easter/Good Friday) and test known dates (e.g. July 4 on Sat/Sun, Thanksgiving, Good Friday 2025/2026).
- **Java 25 on non-default PATH** -> Have `./build.sh` and `./run.sh` check `JAVA_HOME` / `java` and auto-detect `/opt/homebrew/opt/openjdk@25` if `java` on `PATH` is missing or older, failing clearly if Java 25 is unavailable.
- **Documentation word limits (1000 words max for `README.md` and `proposal.md`)** -> Enforce concise writing and verify word counts (`wc -w`) during tasks.
