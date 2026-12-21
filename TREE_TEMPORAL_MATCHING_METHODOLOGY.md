# RITAM — Tree Temporal Matching Methodology

## 1. Spatial Matching Algorithm (`temporal_matcher.py`)
1. **Boundary Scope:** Crowns outside the approved project boundary are classified `OUTSIDE_VALID_COMPARISON` (and outside current detections trigger `OUTSIDE_APPROVED_BOUNDARY_CHANGE`).
2. **Candidate Scoring (1-to-1 Greedy Assignment):**
   - Centroid geodesic distance (`<= max_centroid_dist_m`, default `3.5 m`)
   - Polygon IoU (`intersection.area / union.area`)
   - Crown area similarity (`min(area_a, area_b) / max(area_a, area_b)`)
   - Composite score: `0.50 * IoU + 0.30 * dist_score + 0.20 * area_sim` (accepted if `>= 0.45`).
   - Duplicate matching is prevented by tracking matched historical and current indices.

## 2. Classification & Summary Formulas
- **Historical:** `PERSISTENT`, `POTENTIAL_LOSS`, `AMBIGUOUS` (`confidence < 0.50`), `OUTSIDE_VALID_COMPARISON`.
- **Current:** `EXISTING_CROWN`, `POTENTIAL_NEW_GROWTH`, `AMBIGUOUS_NEW_DETECTION`.
- **Formulas (zero-division guarded):**
  - `Net Crown Count Change = Post-Completion Crown Count - Historical Crown Count`
  - `Potential Crown Loss Rate = Potential Loss Count / Historical Crown Count * 100`
  - `Potential Crown Gain Rate = Potential New-Growth Count / Historical Crown Count * 100`

*(All outputs carry explicit caveats that they are detection-derived estimates, not independently verified removal/planting counts.)*
