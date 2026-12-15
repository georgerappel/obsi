# Orderbook Percentage Deviation (PED) Extension Proposal

## 1. Problem Statement

The baseline OBSI methodology uses a static 5% Orderbook Percentage Deviation (`PED`) threshold across every snapshot. While easy to audit, a single static threshold creates three operational tensions observed for token XYZ:

1. **Weekday vs. off-peak liquidity**: Lower liquidity over weekends and major market holidays forced the baseline threshold up to 5%, leaving normal trading weekdays overly permissive against idiosyncratic exchange issues.
2. **Persistent exchange premiums**: Newly approved constituent exchanges can exhibit a sustained structural basis over the median due to local fiat rails or market segmentation rather than erroneous quotes.
3. **Token unlock liquidity surges**: Pre-announced XYZ unlock events materially deepen order books for roughly 48 hours, during which genuine exchange anomalies can hide inside a 5% band.

## 2. Approaches Evaluated

### Option A — Regime- and Basis-Adjusted PED (Selected)

Option A models the active PED threshold from transparent calendar/event regimes and excludes governance-approved exchange basis solely during deviation screening:

- **Liquidity regime threshold (`calculationTime` + optional `unlockEvents`)**:
  - `1.5%` during an active **48-hour token unlock window** (`unlockStart <= calculationTime <= unlockStart + 48h`), overriding calendar rules because unlock inflows dominate liquidity.
  - `5.0%` during **off-peak periods**: UTC weekends (Saturday/Sunday) and **observed US market (NYSE) holidays** in `America/New_York` (including Friday/Monday weekend observance shifts and Good Friday), reflecting lower institutional participation even for international venues routing through US liquidity centers.
  - `3.0%` on **normal trading weekdays**.
- **Structural basis adjustment (`books[].structuralPremiumPct`)**:
  - An optional governance-approved percentage offset adjusts each book's mid-price solely for median and PED evaluation:
    $$m'_{T,e} = \frac{m_{T,e}}{1 + \mathrm{structuralPremiumPct}_e / 100}$$
  - Surviving books enter consolidation and uncrossing with their **unadjusted** quoted prices and sizes so the published USD index continues to measure actual executable liquidity.

### Option B — Snapshot-Endogenous Depth/Spread-Scaled PED (Rejected)

Option B derives the PED limit dynamically from the snapshot's own cross-exchange dispersion (e.g., Median Absolute Deviation) or observed near-mid depth, without schema changes.

| Criterion | Option A: Regime & Basis-Adjusted | Option B: Snapshot-Endogenous |
| --- | --- | --- |
| Weekend & US holiday regime | Explicit, deterministic calendar | Implicit via observed spread/depth |
| 48h token unlock tightening | Deterministic 48h event window | Implicit if depth rises |
| Persistent exchange premium | Solved via `structuralPremiumPct` | Unsolvable in stateless snapshot |
| Resilience to correlated widening | Immune (threshold is exogenous) | Risk of masking simultaneous glitches |
| Client explainability | High (rule-based governance) | Moderate (statistical scaling) |
| Backwards compatibility | Full (new fields optional) | Full (no schema changes) |

## 3. Selection Rationale

Option A is selected because it directly addresses all three Product Manager concerns while preserving stateless evaluation and clear institutional explainability. Clients can verify why a snapshot used `1.5%`, `3.0%`, or `5.0%` directly from `calculationTime`, published `unlockEvents`, and the NYSE holiday calendar. Crucially, Option B cannot separate a legitimate persistent exchange premium from a one-off glitch without historical cross-snapshot state, and endogenous dispersion bands risk widening precisely when multiple venues experience stress.

Because snapshot ingestion sits behind a `SnapshotSource` abstraction, `unlockEvents` and exchange basis offsets can later be hydrated from an external calendar or governance store rather than inline JSON without changing domain logic.

## 4. Input Schema Changes (`--new-ped`)

All new fields are optional; omitting them preserves full compatibility with baseline snapshots (`data/sample-input.json`):

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `unlockEvents` | `array<string>` (ISO-8601 UTC) | `[]` | Start timestamps of XYZ token unlocks; applies a `1.5%` PED limit for 48 hours inclusive. |
| `books[].structuralPremiumPct` | `number` (`> -100`) | `0` | Approved persistent premium/discount (%) excluded only during PED screening. |

See [data/new-ped.json](data/new-ped.json) for a representative extrapolated snapshot exercising both fields, and [docs/architecture.jpg](docs/architecture.jpg) ([source](docs/architecture.mmd)) for the Hexagonal architecture showing how `PedPolicy` and `SnapshotSource` isolate this extension.

![OBSI Hexagonal Architecture](docs/architecture.jpg)
