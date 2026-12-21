# RITAM — Database Schema & Flyway Migrations

Migrations live in `backend-java/src/main/resources/db/migration/`:
- `V1__baseline_schema.sql`: Compatible baseline for `organizations`, `users`, `projects`, `baselines`, `satellite_scenes`, `change_events`, `mitigation_actions`, `tree_identities`, `evidence_records`, and `audit_logs` with PostGIS `SRID=4326` GIST spatial indexes.
- `V2__obligations_and_enhancements.sql`: Adds `refresh_tokens`, `environmental_obligations`, `tree_verification_history`, and additive columns for baseline NDVI/imagery metadata, monitoring review tracking, MinIO object keys/verification workflow on `evidence_records`, and hash-chained `audit_logs` (`prev_hash`, `record_hash`).
- `V3__document_intelligence_pipeline.sql`: Adds `project_documents`, `document_pages`, `document_processing_jobs`, `document_extractions`, `extracted_project_information`, `extracted_coordinates` (`Point` `SRID=4326`), `project_geometry_reviews` (`MultiPolygon` `SRID=4326`), `extracted_obligations`, and `document_approval_history`.
- `V4__geospatial_intelligence_engine.sql`: Adds `project_geometries`, `project_geometry_versions`, `project_geometry_sources`, `geospatial_reviews`, `geospatial_import_jobs`.
- `V5__satellite_intelligence_and_spatial_baselines.sql`: Adds `satellite_observations` (with GIST footprint & deduplication constraint), `satellite_acquisition_jobs`, `satellite_raster_assets`, `spatial_baselines`, `spatial_baseline_versions`, and `spatial_baseline_approvals`.

All primary keys use `UUID`. Spatial columns use `EPSG:4326` (`MultiPolygon`, `Polygon`, `Point`) with PostGIS `ST_Area(boundary::geography) / 10000.0` for geodetic hectare calculation.
