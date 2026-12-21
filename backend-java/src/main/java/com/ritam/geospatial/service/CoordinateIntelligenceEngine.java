package com.ritam.geospatial.service;

import com.ritam.common.exception.BadRequestException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.document.entity.CoordinateClassification;
import com.ritam.document.entity.ExtractedCoordinate;
import org.locationtech.jts.geom.Point;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class CoordinateIntelligenceEngine {

    private static final Pattern DECIMAL_PAIR = Pattern.compile(
            "^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*°?\\s*([NS])?[,\\s;/]+(-?\\d{1,3}(?:\\.\\d+)?)\\s*°?\\s*([EW])?\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DMS_PAIR = Pattern.compile(
            "^\\s*(\\d{1,2})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]?\\s*([NS])[,\\s;/]+(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]?\\s*([EW])\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DDM_PAIR = Pattern.compile(
            "^\\s*(\\d{1,2})°\\s*(\\d{1,2}\\.\\d+)['′]?\\s*([NS])[,\\s;/]+(\\d{1,3})°\\s*(\\d{1,2}\\.\\d+)['′]?\\s*([EW])\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UTM_PATTERN = Pattern.compile(
            "^\\s*(\\d{1,2})([NS])[,\\s]+(\\d{5,7}(?:\\.\\d+)?)[,\\s]+(\\d{6,8}(?:\\.\\d+)?)\\s*$",
            Pattern.CASE_INSENSITIVE);

    public ExtractedCoordinate parseAndNormalize(
            UUID projectId,
            String rawText,
            Double lat,
            Double lng,
            Double easting,
            Double northing,
            Integer utmZone,
            String hemisphere,
            String sourceCrs,
            String datum,
            CoordinateClassification classification) {

        List<String> warnings = new ArrayList<>();
        String detectedFormat = "UNKNOWN";
        Double resolvedLat = lat;
        Double resolvedLng = lng;
        Double resolvedEasting = easting;
        Double resolvedNorthing = northing;
        Integer resolvedZone = utmZone;
        String resolvedHemi = hemisphere;
        String resolvedCrs = sourceCrs;

        if (resolvedLat == null && resolvedLng == null && rawText != null && !rawText.isBlank()) {
            Matcher dms = DMS_PAIR.matcher(rawText);
            Matcher ddm = DDM_PAIR.matcher(rawText);
            Matcher dec = DECIMAL_PAIR.matcher(rawText);
            Matcher utm = UTM_PATTERN.matcher(rawText);

            if (dms.matches()) {
                resolvedLat = dmsToDecimal(dms.group(1), dms.group(2), dms.group(3), dms.group(4));
                resolvedLng = dmsToDecimal(dms.group(5), dms.group(6), dms.group(7), dms.group(8));
                detectedFormat = "DMS";
                if (resolvedCrs == null || resolvedCrs.isBlank()) resolvedCrs = "EPSG:4326";
            } else if (ddm.matches()) {
                resolvedLat = ddmToDecimal(ddm.group(1), ddm.group(2), ddm.group(3));
                resolvedLng = ddmToDecimal(ddm.group(4), ddm.group(5), ddm.group(6));
                detectedFormat = "DEGREES_DECIMAL_MINUTES";
                if (resolvedCrs == null || resolvedCrs.isBlank()) resolvedCrs = "EPSG:4326";
            } else if (utm.matches()) {
                resolvedZone = Integer.parseInt(utm.group(1));
                resolvedHemi = utm.group(2).toUpperCase();
                resolvedEasting = Double.parseDouble(utm.group(3));
                resolvedNorthing = Double.parseDouble(utm.group(4));
                detectedFormat = "UTM";
            } else if (dec.matches()) {
                resolvedLat = Double.parseDouble(dec.group(1));
                resolvedLng = Double.parseDouble(dec.group(3));
                if ("S".equalsIgnoreCase(dec.group(2))) resolvedLat = -Math.abs(resolvedLat);
                if ("W".equalsIgnoreCase(dec.group(4))) resolvedLng = -Math.abs(resolvedLng);
                detectedFormat = "DECIMAL_DEGREES";
            } else {
                throw new BadRequestException("Unrecognized coordinate format: " + rawText);
            }
        } else if (resolvedEasting != null && resolvedNorthing != null) {
            detectedFormat = "UTM";
        } else if (resolvedLat != null && resolvedLng != null) {
            detectedFormat = "DECIMAL_DEGREES";
        }

        // Handle UTM -> WGS84 (EPSG:4326) conversion only when UTM zone & hemisphere are explicitly known
        if ("UTM".equals(detectedFormat)) {
            if (resolvedZone == null || resolvedZone < 1 || resolvedZone > 60 || resolvedHemi == null || resolvedHemi.isBlank()) {
                warnings.add("UTM Easting/Northing provided without valid UTM zone/hemisphere; CRS cannot be guessed.");
            } else {
                boolean northern = "N".equalsIgnoreCase(resolvedHemi);
                double[] latLng = utmToWgs84(resolvedZone, northern, resolvedEasting, resolvedNorthing);
                resolvedLat = latLng[0];
                resolvedLng = latLng[1];
                int epsg = northern ? 32600 + resolvedZone : 32700 + resolvedZone;
                if (resolvedCrs == null || resolvedCrs.isBlank()) {
                    resolvedCrs = "EPSG:" + epsg;
                }
            }
        }

        if (resolvedCrs == null || resolvedCrs.isBlank()) {
            warnings.add("Source CRS not explicitly specified; flagged for manual review.");
        }

        Point point = null;
        if (resolvedLat != null && resolvedLng != null) {
            if (resolvedLat < -90.0 || resolvedLat > 90.0 || resolvedLng < -180.0 || resolvedLng > 180.0) {
                throw new BadRequestException("Coordinate out of valid WGS84 bounds: lat=" + resolvedLat + ", lng=" + resolvedLng);
            }
            point = GeoJsonUtil.createPoint(resolvedLng, resolvedLat);
        }

        return ExtractedCoordinate.builder()
                .projectId(projectId)
                .rawCoordinateText(rawText != null ? rawText : (resolvedLat + ", " + resolvedLng))
                .latitude(resolvedLat)
                .longitude(resolvedLng)
                .easting(resolvedEasting)
                .northing(resolvedNorthing)
                .utmZone(resolvedZone)
                .utmHemisphere(resolvedHemi)
                .sourceCrs(resolvedCrs)
                .datum(datum != null ? datum : "WGS84")
                .coordinateFormat(detectedFormat)
                .classification(classification != null ? classification : CoordinateClassification.UNKNOWN)
                .validationWarningsJson(warnings)
                .normalizedPoint(point)
                .reviewStatus("PENDING_REVIEW")
                .build();
    }

    public List<ExtractedCoordinate> flagDuplicates(List<ExtractedCoordinate> coords) {
        Set<String> seen = new HashSet<>();
        for (ExtractedCoordinate c : coords) {
            if (c.getLatitude() != null && c.getLongitude() != null) {
                String key = String.format(Locale.US, "%.6f,%.6f", c.getLatitude(), c.getLongitude());
                if (!seen.add(key)) {
                    List<String> w = new ArrayList<>(c.getValidationWarningsJson() != null ? c.getValidationWarningsJson() : List.of());
                    if (!w.contains("Duplicate coordinate detected.")) {
                        w.add("Duplicate coordinate detected.");
                    }
                    c.setValidationWarningsJson(w);
                }
            }
        }
        return coords;
    }

    /**
     * Exact WGS84 UTM to Geographic (lat, lng) inverse transverse Mercator conversion.
     */
    public static double[] utmToWgs84(int zone, boolean northernHemisphere, double easting, double northing) {
        double a = 6378137.0;
        double e = 0.081819190842622;
        double e1sq = 0.006739496742276;
        double k0 = 0.9996;

        double x = easting - 500000.0;
        double y = northernHemisphere ? northing : northing - 10000000.0;

        double m = y / k0;
        double mu = m / (a * (1 - Math.pow(e, 2) / 4.0 - 3 * Math.pow(e, 4) / 64.0 - 5 * Math.pow(e, 6) / 256.0));

        double e1 = (1 - Math.sqrt(1 - Math.pow(e, 2))) / (1 + Math.sqrt(1 - Math.pow(e, 2)));
        double phi1 = mu
                + (3 * e1 / 2.0 - 27 * Math.pow(e1, 3) / 32.0) * Math.sin(2 * mu)
                + (21 * Math.pow(e1, 2) / 16.0 - 55 * Math.pow(e1, 4) / 32.0) * Math.sin(4 * mu)
                + (151 * Math.pow(e1, 3) / 96.0) * Math.sin(6 * mu);

        double n1 = a / Math.sqrt(1 - Math.pow(e * Math.sin(phi1), 2));
        double t1 = Math.pow(Math.tan(phi1), 2);
        double c1 = e1sq * Math.pow(Math.cos(phi1), 2);
        double r1 = a * (1 - Math.pow(e, 2)) / Math.pow(1 - Math.pow(e * Math.sin(phi1), 2), 1.5);
        double d = x / (n1 * k0);

        double latRad = phi1 - (n1 * Math.tan(phi1) / r1) * (
                Math.pow(d, 2) / 2.0
                        - (5 + 3 * t1 + 10 * c1 - 4 * Math.pow(c1, 2) - 9 * e1sq) * Math.pow(d, 4) / 24.0
                        + (61 + 90 * t1 + 298 * c1 + 45 * Math.pow(t1, 2) - 252 * e1sq - 3 * Math.pow(c1, 2)) * Math.pow(d, 6) / 720.0);

        double lonOrigin = (zone - 1) * 6.0 - 180.0 + 3.0;
        double lonRad = (d
                - (1 + 2 * t1 + c1) * Math.pow(d, 3) / 6.0
                + (5 - 2 * c1 + 28 * t1 - 3 * Math.pow(c1, 2) + 8 * e1sq + 24 * Math.pow(t1, 2)) * Math.pow(d, 5) / 120.0)
                / Math.cos(phi1);

        double lat = Math.round(Math.toDegrees(latRad) * 1_000_000.0) / 1_000_000.0;
        double lng = Math.round((lonOrigin + Math.toDegrees(lonRad)) * 1_000_000.0) / 1_000_000.0;
        return new double[]{lat, lng};
    }

    private double dmsToDecimal(String d, String m, String s, String dir) {
        double val = Double.parseDouble(d) + Double.parseDouble(m) / 60.0 + Double.parseDouble(s) / 3600.0;
        if ("S".equalsIgnoreCase(dir) || "W".equalsIgnoreCase(dir)) val = -val;
        return Math.round(val * 1_000_000.0) / 1_000_000.0;
    }

    private double ddmToDecimal(String d, String m, String dir) {
        double val = Double.parseDouble(d) + Double.parseDouble(m) / 60.0;
        if ("S".equalsIgnoreCase(dir) || "W".equalsIgnoreCase(dir)) val = -val;
        return Math.round(val * 1_000_000.0) / 1_000_000.0;
    }
}
