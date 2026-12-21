# RITAM — Phase 6 Risk Scoring Methodology

## Configurable Weights (`risk_scoring_configurations`, `v1.0-default`)

| Dimension | Default Weight | Notes |
|---|---:|---|
| Fulfilment Gap | 0.25 | Obligation-specific deterministic formula |
| Deadline Risk | 0.20 | Remaining/overdue days; marked unavailable if no deadline exists |
| Environmental Change | 0.20 | Derived from Phase 5 vegetation decline / change zones |
| Evidence Quality | 0.15 | Missing/unverified evidence scores 75.0 (never low risk) |
| Historical Performance | 0.10 | Action tracking history |
| Unresolved Alerts | 0.10 | Count of open project/obligation alerts |

## Weight Normalization for Unavailable Dimensions
Unavailable dimensions are **never hidden** inside a zero score: they are excluded from the active weight denominator and reported explicitly in `unavailableDimensions` alongside `assessmentCompletenessPct`.

$$\text{RiskScore} = \frac{\sum_{d \in \text{Available}} (\text{Score}_d \times w_d)}{\sum_{d \in \text{Available}} w_d}$$

## Risk Categories
- **0–24:** `LOW`
- **25–49:** `MODERATE`
- **50–74:** `HIGH`
- **75–100:** `CRITICAL`
