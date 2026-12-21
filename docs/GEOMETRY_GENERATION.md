# RITAM — Geometry Generation & Import

Implemented in `GeometryEngineService` (`backend-java`):
- **Supported Geometries:** `Point`, `MultiPoint`, `LineString`, `Polygon`, `MultiPolygon` (`SRID=4326`).
- **Vertex Rules:** Refuses polygon generation from `< 3` boundary vertices; never connects unrelated points.
- **KML / KMZ / GeoJSON Import:**
  - `GeoJSON`: `Feature`, `FeatureCollection`, `Polygon`, `MultiPolygon`, `Point`, `MultiPoint`, `LineString`.
  - `KML`: XXE-safe XML parsing of `<Polygon>`, `<LineString>`, `<Point>`, `<coordinates>`.
  - `KMZ`: `ZipInputStream` extraction of `.kml` entry + KML parsing.
  - Original uploaded files are preserved in MinIO with SHA-256 hashes and tracked in `geospatial_import_jobs` & `project_geometry_sources`.
