# Spec Delta: OBSI Calculation

## Purpose

Defines the deterministic Order Book Snapshot Index (OBSI) calculation from a single constituent exchange snapshot, including structural and deviation screening, consolidation, uncrossing, price-volume curve evaluation, utilized depth detection, exponential weighting, and failure semantics.

## ADDED Requirements

### Requirement: Input snapshot validation
The system SHALL validate top-level snapshot fields before calculation, failing immediately if `calculationTime` is missing or not a valid ISO-8601 UTC timestamp, if `books` is missing or not an array, or if any book omits a non-empty unique `exchange` identifier.

#### Scenario: Malformed top-level input
- **WHEN** `calculationTime` is invalid or missing, `books` is missing/non-array, or duplicate/empty `exchange` names appear
- **THEN** the calculation fails before screening and reports an input error

### Requirement: Entry and structural book screening
For each constituent book, the system SHALL discard any bid or ask entry that is not a two-element numeric pair with strictly positive price and size, and SHALL exclude the book if its structure is unreadable, either side is empty after entry screening, or its highest remaining bid price is greater than or equal to its lowest remaining ask price.

#### Scenario: Crossed individual book excluded
- **WHEN** a constituent book has best bid `100.6` and best ask `100.5` (such as `Gamma` in `data/sample-input.json`)
- **THEN** that book is excluded from further calculation and its exchange name is recorded

#### Scenario: Unsorted levels in book input
- **WHEN** a constituent book's `bids` or `asks` array is not pre-sorted by price
- **THEN** best bid is determined as the maximum valid bid price and best ask as the minimum valid ask price

### Requirement: Baseline percentage deviation (PED) screening
For all structurally valid books, the system SHALL compute top-of-book mid-price $m_{T,e} = (b_{T,e}^{\mathrm{best}} + a_{T,e}^{\mathrm{best}}) / 2$, compute the median $\widetilde{m}_T$ (mean of middle two when count is even), compute $\mathrm{PED}_{T,e} = 100 \cdot |m_{T,e} - \widetilde{m}_T| / \widetilde{m}_T$, and exclude a book only if $\mathrm{PED}_{T,e} > 5$ (a book at exactly `5%` passes).

#### Scenario: Outlier exchange excluded at 5% boundary
- **WHEN** valid books yield $\widetilde{m}_T = 100.25$ and an exchange has mid-price `150.0` (such as `Delta` in `data/sample-input.json`)
- **THEN** its $\mathrm{PED}_{T,e} > 5$ and the exchange is excluded, while an exchange with $\mathrm{PED}_{T,e} = 5.0$ passes

#### Scenario: Excluded exchanges preserve input order
- **WHEN** multiple books are excluded across structural and PED checks
- **THEN** `metadata.excludedExchanges` lists every excluded exchange in its original `books` input order

#### Scenario: All books fail screening
- **WHEN** zero constituent books survive structural and PED screening
- **THEN** the calculation fails and no index value is published

### Requirement: Consolidation and uncrossing
The system SHALL merge surviving books by summing sizes at identical bid prices (ordered highest to lowest) and identical ask prices (ordered lowest to highest), and SHALL iteratively subtract the smaller top-of-book size from both sides and remove zero-residual levels while best bid is greater than or equal to best ask.

#### Scenario: Crossed consolidated book uncrossed
- **WHEN** surviving books from different exchanges overlap (`bestBid >= bestAsk`)
- **THEN** overlapping volume is consumed until `bestBid < bestAsk` or one side is exhausted

#### Scenario: Uncrossing exhausts one side
- **WHEN** uncrossing empties all bid levels or all ask levels
- **THEN** the calculation fails and no index value is published

### Requirement: Utilized depth and weighted index value
At spacing $s = 1$ XYZ and cutoff $D = 0.005$, the system SHALL compute $\operatorname{midPV}_T(v)$ and $\operatorname{midSV}_T(v)$ with exact decimal comparisons for $\operatorname{midSV}_T(v) \le D$, determine $v_T = \max\{v_i : \operatorname{midSV}_T(v_i) \le D \land \operatorname{midSV}_T(v_{i+1}) > D\}$ where both curves are defined, normalize $\lambda e^{-\lambda v}$ ($\lambda = 1 / (0.3 v_T)$) over $v \in \{s, \dots, v_T\}$, and round $\mathrm{OBSI}_T$ to two decimal places via Java `HALF_UP`.

#### Scenario: Sample snapshot produces published OBSI
- **WHEN** `data/sample-input.json` is evaluated under baseline rules
- **THEN** `Gamma` and `Delta` are excluded, `utilizedDepth` is `"4"`, and `value` is published to two decimal places (`HALF_UP`)

#### Scenario: Empty utilized depth set
- **WHEN** consolidated depth cannot cover $v_1$ and $v_2$, or $\operatorname{midSV}_T$ never crosses from $\le D$ to $> D$ before either side ends
- **THEN** the calculation fails and no index value is published
