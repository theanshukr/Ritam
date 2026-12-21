# RITAM — Phase 6: AI Risk Intelligence

Phase 6 evaluates environmental obligation fulfilment and calculates explainable, reproducible risk scores by combining Phase 1 obligations, Phase 2 geometry, Phase 3 baselines, Phase 4 observations, Phase 5 environmental change assessments, mitigation actions, and verified evidence records.

## Core Capabilities
1. **Obligation Intelligence & Normalization:** Maps `EnvironmentalObligation` categories (`COMPENSATORY_PLANTATION`, `TREE_SURVIVAL`, `VEGETATION_PROTECTION`, `WATER_CONSERVATION`, `LAND_RESTORATION`, `REGULATORY_CONDITION`) without inventing missing targets or deadlines.
2. **Deterministic Fulfilment Engine:**
   - Plantation fulfilment: `(verified_quantity / target_quantity) * 100`.
   - Tree survival: `(surviving_quantity / verified_quantity) * 100` compared against explicit obligation criteria.
   - Vegetation protection: links Phase 5 change assessments and spatial overlap with `EnvironmentalChangeZone`s; recommends `FIELD_INSPECTION` without declaring illegal violations.
3. **Deadline & Schedule Risk:** Computes `remainingDays` and `overdueDays`; marks missing deadlines in `unavailableDimensions` rather than fabricating schedule risk.
4. **Deduplicated Risk Alerts & Lifecycle:** Generates alerts (`OPEN`, `ACKNOWLEDGED`, `UNDER_REVIEW`, `ACTION_REQUIRED`, `RESOLVED`, `DISMISSED`) with `dedupKey` protection.
5. **Qwen3-VL-2B Advisory Explanation:** Calls `POST /interpret-risk` with deterministic scores and evidence gaps; never modifies risk scores or targets, and falls back gracefully if AI is unavailable.
6. **Human Review:** Advisory only — requires `ADMIN` / `AUTHORITY` approval with full audit history.
