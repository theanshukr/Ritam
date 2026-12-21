# RITAM — Phase 4 Architecture (Satellite Intelligence)

- **Provider Abstraction (`com.ritam.satellite.provider`):**
  - `SatelliteDataProvider` interface (`SENTINEL_2`, `SENTINEL_1`).
  - `Sentinel2Provider`: Copernicus CDSE Sentinel-2 L2A Catalog Search + Statistical NDVI + Process PNG overlays.
  - `Sentinel1Provider`: Copernicus CDSE Sentinel-1 GRD SAR VV/VH Catalog Search + Process PNG overlays.
- **Persistence (`V5`):** `satellite_observations` (deduplicated by `(project_id, scene_id, mission)`), `satellite_acquisition_jobs` (async state + retry attempts), `satellite_raster_assets` (MinIO storage + SHA-256 + statistics).
- **Python Raster Service (`ai/ritam-raster-service/`):** NumPy/Shapely/PyProj CRS validation, boundary clipping, SCL cloud masking, NoData exclusion, and NDVI statistics.
