# RITAM — Phase 3 Architecture (Spatial Baseline Engine)

```text
Approved Project Boundary (Phase 2: ProjectGeometry status=APPROVED)
   │
   ▼
Pre-Project Window (baseline_period_start .. baseline_period_end, distinct from EC & Commencement dates)
   │
   ▼
Phase 4 Satellite Observations (Sentinel-2 L2A / Sentinel-1 SAR)
   │
   ├──► Insufficient low-cloud scenes ──► status=INCOMPLETE, qualityFlag=INSUFFICIENT_IMAGERY
   └──► Sufficient scenes/assets     ──► NDVI, Vegetation Density, Land Cover Estimate, Water Coverage
   │
   ▼
SpatialBaseline + SpatialBaselineVersion (formulas + processing params + source observation IDs)
   │
   ▼
Human Review & Authority Approval (SpatialBaselineApproval -> APPROVED / REJECTED)
```
