# RITAM — Coordinate Intelligence Engine

Implemented in `CoordinateIntelligenceEngine` (`backend-java`):
- **Supported Formats:** Decimal degrees (`28.7041, 77.5028`), DMS (`28°42'15.0"N, 77°30'10.0"E`), Degrees-Decimal-Minutes (`28°42.25'N, 77°30.167'E`), and UTM (`43N 744512 3177821` or explicit `easting`, `northing`, `utm_zone`, `hemisphere`).
- **UTM -> WGS84 Conversion:** Exact inverse transverse Mercator projection (`utmToWgs84`) preserving original `easting`, `northing`, `utm_zone`, `utm_hemisphere`, and `EPSG:326xx`/`327xx` source CRS.
- **Safety:** Never guesses an unspecified CRS (flags `Source CRS not explicitly specified`), validates `[-90..90]` / `[-180..180]`, and flags duplicate coordinates.
