# RITAM — Tree & Plantation Verification Methodology

## 1. Scientific Guardrails
- **Single-Image Rule:** A single photograph or orthomosaic cannot establish when a tree was planted or verify plantation survival.
- **COCO Limitation:** Pretrained COCO `pottedplant` is never mapped to `tree`; `tree_count` remains `0` until a tree-specific checkpoint is active.
- **Georeferencing Rule:** Unreferenced field photos never produce crown polygons (`georeferencing_available = false`).

## 2. Three-Stage Temporal Model (`T0` / `T1` / `T2`)
1. **`T0_BASELINE`:** Pre-plantation georeferenced orthomosaic establishing pre-existing tree crowns.
2. **`T1_POST_PLANTATION`:** Post-plantation georeferenced orthomosaic (`1–5 cm` GSD for saplings).
3. **`T2_SURVIVAL`:** Subsequent survival monitoring orthomosaic.

## 3. Temporal Classifications (`TreeTemporalMatch`)
| Classification | Meaning | Authority Action |
|---|---|---|
| `EXISTING_TREE` | Baseline crown matched within `matchRadiusMeters` (1-to-1 duplicate prevention) | Candidate verified |
| `NEWLY_DETECTED_CANDIDATE` | Unmatched crown in `T1`/`T2` (could be new planting, missed `T0` detection, seasonal leaf-on, or angle shift) | Requires field confirmation |
| `PREVIOUSLY_DETECTED_MISSING` | `T0` crown absent in `T1` | Requires review |
| `POSSIBLE_DEAD_OR_REMOVED` | `T0`/`T1` crown absent in `T2_SURVIVAL` | Field inspection |
| `UNCERTAIN_OBSERVATION` | Emitted automatically if imagery lacks georeferencing or GSD `> 1.0 m` (e.g., Sentinel-2 `10 m`) | Field verification required |
