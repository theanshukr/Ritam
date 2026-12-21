# RITAM — Phase 5 Architecture

```
React (EnvironmentalChangeDetectionView.jsx)
  │  REST + JWT
  ▼
Spring Boot (EnvironmentalChangeController -> EnvironmentalChangeService)
  ├── Validates APPROVED ProjectGeometry & SpatialBaselineVersion
  ├── Calls Python Raster Service (:8094 POST /process/change-detection)
  ├── Persists NDVI_DELTA_GEOTIFF via ObjectStorageService (local://ritam/...)
  ├── Persists 9 Flyway V6 tables (assessments, observations, metrics,
  │   change_zones [PostGIS], raster_assets, comparisons, ai_interpretations,
  │   evidence, review_history) + ChangeEvent in monitoring
  └── Calls Qwen3-VL-2B (:8093 POST /interpret-change) with deterministic fallback
```
