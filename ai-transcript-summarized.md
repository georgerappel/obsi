# AI Usage Transcript (`ai-transcript.md`)

**Tool / Model**: Antigravity agent (Gemini 4 Hydrogen and Gemini 4 Neon for the final calculation/spec audit) in `/Users/rappel/projetos/obsi`.
**Redactions**: None required (no secrets, credentials, or personal PII were included in prompts or outputs).

---

## Session Summary & Evaluation Trace

### 1. Discovery, Methodology Alignment, and Critical Clarification (Effective Prompting & Critical Evaluation)

- **User Prompt**: Initiated `/openspec-explore` requesting a Java 25 Hexagonal CLI for OBSI with high-precision financial arithmetic, `O(K)`-friendly data structures for large inputs, an extrapolated benchmark dataset, `README.md`, and `ai-transcripts.md`. The prompt initially assumed `"PED"` meant *"Price Elasticity of Demand"*.
- **AI Verification & Correction**: Before writing any code, the agent inspected [obsi-methodology.md](obsi-methodology.md), [CF Benchmarks Engineering Take-Home Technical Assessment.pdf](CF%20Benchmarks%20Engineering%20Take-Home%20Technical%20Assessment.pdf), and [data/sample-input.json](data/sample-input.json). It flagged the terminology conflict immediately: in the specification, `PED` stands for **Orderbook Percentage Deviation** from the median top-of-book mid-price $\widetilde{m}_T$ (5% baseline limit), not Price Elasticity of Demand. It also surfaced minor spec divergences (`ai-transcript.md` singular vs plural, and `README.md` / `proposal.md` 1,000-word limits).
- **User Decision**: Confirmed following `obsi-methodology.md` for Task 1, using singular `ai-transcript.md`, and repurposing `data/new-ped.json` as the extrapolated performance fixture so it serves both Task 2 and local benchmarking.

### 2. Task 2 Proposal Exploration & Iterative Refinement

- **AI Proposal Tradeoff**: Compared two stateless `--new-ped` designs:
  - *Option A (Regime- & Basis-Adjusted PED)*: Explicit UTC weekend/weekday regimes, optional 48h `unlockEvents`, and optional `books[].structuralPremiumPct` excluded only from PED screening.
  - *Option B (Snapshot-Endogenous PED)*: Dynamic depth/spread scaling with zero schema changes.
- **User Refinement**: Selected **Option A** and added **US market (NYSE) holidays** to the off-peak liquidity regime alongside UTC weekends (since US liquidity centers drive global crypto flows), plus requested a Mermaid architecture diagram in `docs/architecture.mmd` for manual export and reference in `proposal.md`.
- **Plan Capture**: Captured the agreed specification, Hexagonal design, $O(L + K \log K)$ / $O(K)$ plateau algorithms, and 11-task checklist under `openspec/changes/implement-obsi-cli/` and validated with `openspec validate`.

### 3. Implementation & Bug Catches Across Turns (Critical Evaluation & Knowing Limits)

- **Maven Wrapper & Offline Test Runner**: Environment lacked global `mvn` and `~/.m2`. Bootstrapped Apache Maven Wrapper `3.3.2` (`mvnw` + Maven `3.9.9`) and added offline-first caching logic in `build.sh` (`-o` when `jackson-databind` and `surefire-junit-platform` are cached locally, falling back otherwise). Caught a gap where initial `./build.sh` had zero tests and missed caching `surefire-junit-platform` until unit tests were added.
- **Mathematical Invariant Caught by Unit Testing**:
  - While testing `ConsolidationService` side exhaustion, two individually valid books (`bestBid < bestAsk`) failed to trigger exhaustion. Manual proof showed why: across any set of valid constituent books, the book owning the lowest ask $a_{\min}$ always has at least one bid $b < a_{\min}$, and symmetrically for $b_{\max} < a_{\max}$. Updated the unit test to supply an unscreened crossed input directly to verify `ConsolidationService`'s exhaustion guard.
- **BigDecimal Scale & Normalization Catch**:
  - `ConsolidationService` normalizes price map keys via `stripTrailingZeros()` so `100.0` and `100.00` merge accurately; `BigDecimal.equals` failed in an initial unit test (`"100"` vs `"1E+2"`), confirming the test should assert numerical equivalence via `compareTo == 0`.
- **Precision & Complexity Choices (Where AI Output Was Constrained/Verified)**:
  - Rather than trusting `double` for $\lambda e^{-\lambda v}$ or naive $O(V/s)$ loops, implemented cross-multiplied exact comparisons for PED and `midSV <= 0.005`, a 42-digit range-reduced `BigDecimalMath.exp`, and an $O(K)$ plateau + geometric-series evaluator, cross-checked by an independent brute-force unit-step oracle in `DepthAndIndexServiceTest` and verified by hand against `data/sample-input.json` ($v_T = 4$, `OBSI = 100.23`).
  - Rather than installing `mmdc`/Node or relying on generative image AI (which can distort diagram labels), placed the deterministic Mermaid source in `docs/architecture.mmd` for manual image export as requested.

### 4. Spec Formatting, `.gitignore`, and Initial Verification

- Fixed inline LaTeX/formatting issues in `openspec/changes/implement-obsi-cli/specs/{adaptive-ped-policy,obsi-calculation}/spec.md` after user review, confirmed manual export of `docs/architecture.jpg`, and added `.gitignore` for `.DS_Store` and Maven/Java build artifacts.
- Executed `./build.sh` (17/17 JUnit 5 tests passing), `./run.sh data/sample-input.json` (`value = "100.23"`, `utilizedDepth = "4"`), `./run.sh --new-ped data/new-ped.json` (`value = "100.83"`, `utilizedDepth = "676"` in `0.228s`), and failure-path verification (`exit=1`, `stderr` failure JSON).

### 5. Design Q&A, Critical Review of AI Defaults, and In-Memory Benchmark

- **User Questioning & Scope Pushback**:
  - Questioned the `1.5%` 48h unlock limit and the goal of the $O(K)$ two-index sweep (`DepthAndIndexService`).
  - Flagged that `1.5%` and related cutoffs/percentages were AI-chosen defaults requiring Product sign-off, and pointed out two issues with `UsMarketHolidayCalendar`: calculating NYSE holidays in application code is out of scope for the index engine, and it adds unnecessary unit tests (should be a dedicated internal/external calendar service in production).
  - Requested an **in-memory algorithm-only benchmark** excluding file I/O and JSON parsing.
- **Resolution & Git Sync**:
  - Added the `UsMarketHolidayCalendar` critique, **Review with Product Team** section, and `CalculateObsiUseCase` in-memory benchmark to `README.md`.
  - Pulled upstream `README.md` edits from `origin/main`, resolved merge conflicts, committed (`fc0b345`), and pushed.

### 6. Higher-Model Audit, Defect Fixes, and Final Verification

- **Prompt**: User switched to Gemini 4 Neon (High) to audit the **Review with Product Team** list against the reference docs and verify all calculations against `obsi-methodology.md` and the assessment spec.
- **Trimming Non-TBD Items**: Removed items already settled in the PM notes or methodology (`~48h` unlock window, `5%` weekend limit, excluding structural premium only from PED, and `UsMarketHolidayCalendar` engineering gap), keeping only true Product TBDs (`1.5%`/`3.0%` thresholds, NYSE holiday scope/timezones, inclusive `[start, start + 48h]` cutoff and unlock precedence, and multiplicative basis formula/negative-discount rules/governance cadence).
- **Two Calculation Defects Caught & Fixed**:
  1. **Extreme-depth negative weights & `lambda` truncation** (`DepthAndIndexService`, `BigDecimalMath`): When $v_T > 3.33 \times 10^{24}$, the linear fallback produced negative weights on wide plateaus and `lambda` was truncated to 34 digits (`DECIMAL128`) before 42-digit weighting. Replaced with cancellation-free `BigDecimalMath.oneMinusExpNeg(x, mc)`, 42-digit `lambda`, chained `rStart`, and a $v_T = 10^{25}$ regression test in `DepthAndIndexServiceTest`.
  2. **NYSE Rule 7.2 New Year's Day Saturday observance** (`UsMarketHolidayCalendar`, `AdaptivePedPolicyTest`): Fixed Friday Dec 31 not being observed as a holiday when Jan 1 falls on Saturday.
- **Final Verification**:
  - `./build.sh`: **18/18 JUnit 5 tests passing**; `README.md` at **847 words** (under the 1,000-word limit).
  - `./run.sh data/sample-input.json` → `value = "100.23"`, `utilizedDepth = "4"`, `excludedExchanges = ["Gamma", "Delta"]`.
  - `./run.sh --new-ped data/new-ped.json` → `value = "100.83"`, `utilizedDepth = "676"`, `excludedExchanges = ["Gamma", "Delta"]`.
  - In-memory algorithm benchmark (excluding file I/O & JSON parse): `sample-input.json` **0.039 ms** mean (**25,642 snaps/s**); `new-ped.json` (10,052 levels) **2.105 ms** mean (**475.1 snaps/s**).
