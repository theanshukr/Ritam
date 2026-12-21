# RITAM — Geospatial Validation

`GeometryEngineService.validateGeometry(...)` performs:
- WGS84 coordinate bounds checking
- Polygon ring closure & duplicate consecutive vertex detection
- Topology / self-intersection detection via JTS `IsValidOp`
- Non-destructive repair suggestion (`buffer(0)`) returned in `suggested_corrected_geometry` without mutating source geometry
- Overlap detection against existing approved `Project.boundary`
- Area calculation in hectares (`ST_Area(geometry_data::geography) / 10000.0` on PostGIS, WGS84 geodesic fallback in H2 test mode)
