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

Option B derives the PED limit dynamically from the snapshot's own order book state—for example, scaling tolerance inversely with near-mid consolidated depth or cross-exchange dispersion (such as Median Absolute Deviation)—with zero schema changes or external event feeds. Because it reads liquidity directly from the books, it reacts automatically to unscheduled market shocks (surprise macro news, sudden weekday liquidity drains, or unexpected volume surges) and transitions smoothly rather than stepping abruptly at 48-hour or midnight boundaries.

| Criterion | Option A: Regime & Basis-Adjusted | Option B: Snapshot-Endogenous |
| --- | --- | --- |
| Weekend & US holiday regime | Explicit, deterministic calendar | Adapts organically to observed depth/spread |
| Scheduled 48h token unlocks | Deterministic 48h window (step-function cutoff) | Smooth tightening as near-mid depth rises |
| Unscheduled market shocks | Blind (stuck on static calendar rule) | Reacts automatically in real time |
| Operational / feed dependency | Requires curated `unlockEvents` and basis config | None (self-contained within order books) |
| Persistent exchange premium | Solved via `structuralPremiumPct` | Unsolvable in a stateless single snapshot |
| Multi-venue stress / spoofing | Immune (threshold is exogenous) | Pro-cyclical widening or depth-spoofing risk |
| Client explainability | High (published rule-based schedule) | Moderate (continuous market-derived formula) |
| Backwards compatibility | Schema-compatible only (optional fields parse, but `--new-ped` alters weekday results and needs fields for full accuracy) | Zero schema changes (legacy payloads need no enrichment, though `--new-ped` still alters outputs vs. static 5%) |

## 3. Selection Rationale

Option A is selected despite trading away Option B's automatic reactivity to unscheduled liquidity shocks and zero-feed simplicity. For a regulated benchmark, two requirements dominate:

1. **Persistent exchange basis**: Option B cannot distinguish a legitimate structural fiat/regional premium from a stale or broken venue in a stateless snapshot, whereas Option A isolates approved basis explicitly.
2. **Stress resilience and auditability**: Endogenous dispersion bands risk widening precisely when multiple venues glitch simultaneously (or tightening under spoofed depth), whereas Option A allows clients to verify `1.5%`, `3.0%`, or `5.0%` deterministically from `calculationTime`, published `unlockEvents`, and the NYSE calendar.

Because snapshot ingestion sits behind `SnapshotSource`, `unlockEvents` and basis offsets can later be hydrated from a governance store rather than inline JSON—and a future iteration could layer bounded endogenous depth scaling inside Option A's governance caps.

## 4. Input Schema Changes (`--new-ped`)

New fields are optional for **schema backwards compatibility**—unmodified baseline files (`data/sample-input.json`) parse cleanly using defaults, though `--new-ped` is **not behaviorally identical** on legacy payloads (weekdays still tighten from `5.0%` to `3.0%`, and omitting these fields bypasses unlock/basis adjustments; exact baseline behavior is preserved by omitting `--new-ped`):

| Field | Type | Default | Meaning |
| --- | --- | --- | --- |
| `unlockEvents` | `array<string>` (ISO-8601 UTC) | `[]` | Start timestamps of XYZ token unlocks; applies a `1.5%` PED limit for 48 hours inclusive. |
| `books[].structuralPremiumPct` | `number` (`> -100`) | `0` | Approved persistent premium/discount (%) excluded only during PED screening. |

See [data/new-ped.json](data/new-ped.json) for a representative extrapolated snapshot exercising both fields, and [docs/architecture.jpg](docs/architecture.jpg) ([source](docs/architecture.mmd)) for the Hexagonal architecture showing how `PedPolicy` and `SnapshotSource` isolate this extension.

![OBSI Hexagonal Architecture](docs/architecture.jpg)
