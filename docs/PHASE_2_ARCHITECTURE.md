# RITAM — Phase 2 Architecture (Project Geospatial Intelligence)

```text
Phase 1 Extracted Coordinates / Manual Coordinates / KML / KMZ / GeoJSON / MapLibre Draw
   │
   ▼
CoordinateIntelligenceEngine (Decimal / DMS / DDM / UTM -> WGS84 EPSG:4326)
   │
   ▼
GeometryEngineService (Point / MultiPoint / LineString / Polygon / MultiPolygon + Validation)
   │
   ▼
GeospatialService (ProjectGeometryVersion + ProjectGeometrySource + GeospatialReview)
   │
   ▼
React MapLibre Review UI (GeospatialIntelligenceView.jsx)
   │  (Approved Emerald vs Candidate Amber-Dashed vs Classified Points)
   ▼
Authority Approval -> PostGIS Persistence (projects.boundary SRID=4326 + ST_Area)
```
