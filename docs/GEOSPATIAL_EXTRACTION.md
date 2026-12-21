# RITAM — Geospatial Extraction & Intelligence Engine

Implemented in `GeospatialIntelligenceService` (`backend-java`):
1. **Candidate Extraction:** Combines Qwen `geography.coordinates` with deterministic regex scanning for DMS (`28°42'15.0"N, 77°30'10.0"E`) and Decimal Degrees across all PDF pages.
2. **Classification:** Assigns `PROJECT_CENTRE`, `PROJECT_BOUNDARY_VERTEX`, `SURVEY_POINT`, `PLANTATION_LOCATION`, `TREE_FELLING_ZONE`, `FOREST_BOUNDARY`, `REFERENCE_LOCATION`, or `UNKNOWN`.
3. **CRS & Validation:** Validates WGS84 bounds (`[-180..180]`, `[-90..90]`), flags missing/ambiguous CRS or UTM Easting/Northing without guessing, and prevents boundary polygon generation from fewer than 3 boundary vertices.
4. **Human Review Gate:** Stores `extracted_coordinates` and `project_geometry_reviews` (`PENDING_REVIEW`); only explicit reviewer approval updates `projects.boundary` (`SRID=4326`).
