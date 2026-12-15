# Spec Delta: Adaptive PED Policy

## Purpose

Defines the `--new-ped` regime- and basis-adjusted Orderbook Percentage Deviation (PED) extension, adapting the active deviation threshold for weekday, weekend, US market holiday, and 48-hour token unlock regimes while excluding governance-approved exchange structural premiums from PED evaluation.

## ADDED Requirements

### Requirement: Calendar and unlock-aware PED threshold selection
When `--new-ped` is enabled, the system SHALL select the active PED threshold from `calculationTime` and optional `unlockEvents` as follows: `1.5%` if `calculationTime` falls within `[unlockStart, unlockStart + 48 hours]` for any timestamp in `unlockEvents`; otherwise `5.0%` if `calculationTime` falls on a UTC weekend (Saturday or Sunday) or an observed US market holiday (NYSE calendar in `America/New_York`); otherwise `3.0%` on normal trading weekdays.

#### Scenario: Normal weekday tightens threshold
- **WHEN** `--new-ped` evaluates a non-holiday weekday UTC timestamp outside any unlock window
- **THEN** the active PED limit is `3.0%` instead of `5.0%`

#### Scenario: Weekend or US market holiday widens threshold to off-peak limit
- **WHEN** `--new-ped` evaluates a Saturday/Sunday UTC timestamp or an observed US market holiday (e.g., Thanksgiving, Independence Day observed, Christmas observed, Good Friday) outside any unlock window
- **THEN** the active PED limit is `5.0%`

#### Scenario: Active 48-hour unlock window tightens threshold
- **WHEN** `calculationTime` is within 48 hours inclusive of an entry in `unlockEvents` (`0 <= calculationTime - unlockStart <= 48h`)
- **THEN** the active PED limit is `1.5%`, overriding weekday and off-peak regimes

#### Scenario: Malformed unlockEvents input
- **WHEN** `unlockEvents` is present and is not an array of valid ISO-8601 UTC timestamps
- **THEN** the calculation fails with an input validation error

### Requirement: Structural exchange premium exclusion in PED
When `--new-ped` is enabled, each book MAY specify an optional numeric `structuralPremiumPct` (greater than `-100`, defaulting to `0` if omitted); the system SHALL adjust the book's mid-price as $m'_{T,e} = m_{T,e} / (1 + \mathrm{structuralPremiumPct}_e / 100)$ solely for computing $\widetilde{m}'_T$ and $\mathrm{PED}_{T,e}$, while retaining raw unadjusted book prices and sizes for consolidation and index calculation.

#### Scenario: Exchange with persistent structural premium passes PED
- **WHEN** an exchange trades at a `+2.5%` structural premium with `structuralPremiumPct: 2.5` during a `1.5%` unlock window
- **THEN** its adjusted mid-price aligns with the median for PED evaluation and the exchange is not excluded, while its original quoted book levels enter consolidation unchanged

#### Scenario: Invalid structuralPremiumPct value
- **WHEN** a book supplies a non-numeric `structuralPremiumPct` or a value `<= -100`
- **THEN** the calculation fails or rejects the non-conforming input per snapshot input validation rules

#### Scenario: Backwards compatibility without optional fields
- **WHEN** `--new-ped` is invoked on a baseline snapshot lacking `unlockEvents` and `structuralPremiumPct`
- **THEN** the calculation succeeds using calendar regime rules and zero structural premium defaults
