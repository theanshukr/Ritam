package com.ritam.common.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.ritam.common.exception.BadRequestException;
import org.locationtech.jts.geom.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility for converting between GeoJSON (Polygon, MultiPolygon, Point) and JTS Geometries in SRID 4326 (WGS84),
 * plus WGS84 ellipsoidal geodetic area calculation (Hectares) when executing outside native PostGIS ST_Area.
 */
public final class GeoJsonUtil {

    public static final int SRID_WGS84 = 4326;
    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), SRID_WGS84);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GeoJsonUtil() {}

    public static MultiPolygon parseMultiPolygon(JsonNode geoJson) {
        if (geoJson == null || !geoJson.has("type") || !geoJson.has("coordinates")) {
            throw new BadRequestException("Invalid GeoJSON boundary: 'type' and 'coordinates' are required");
        }
        String type = geoJson.get("type").asText();
        JsonNode coords = geoJson.get("coordinates");
        MultiPolygon mp;
        if ("Polygon".equalsIgnoreCase(type)) {
            Polygon poly = buildPolygon(coords);
            mp = GEOMETRY_FACTORY.createMultiPolygon(new Polygon[]{poly});
        } else if ("MultiPolygon".equalsIgnoreCase(type)) {
            List<Polygon> polygons = new ArrayList<>();
            for (JsonNode polyCoords : coords) {
                polygons.add(buildPolygon(polyCoords));
            }
            mp = GEOMETRY_FACTORY.createMultiPolygon(polygons.toArray(new Polygon[0]));
        } else {
            throw new BadRequestException("Unsupported geometry type: " + type + ". Must be Polygon or MultiPolygon.");
        }
        mp.setSRID(SRID_WGS84);
        if (!mp.isValid()) {
            throw new BadRequestException("Invalid geometry topology");
        }
        return mp;
    }

    public static Polygon parsePolygon(JsonNode geoJson) {
        if (geoJson == null || !geoJson.has("type") || !geoJson.has("coordinates")) {
            throw new BadRequestException("Invalid GeoJSON polygon");
        }
        String type = geoJson.get("type").asText();
        if (!"Polygon".equalsIgnoreCase(type)) {
            throw new BadRequestException("Expected Polygon geometry, got " + type);
        }
        Polygon poly = buildPolygon(geoJson.get("coordinates"));
        poly.setSRID(SRID_WGS84);
        return poly;
    }

    public static Point createPoint(double lng, double lat) {
        if (lng < -180.0 || lng > 180.0 || lat < -90.0 || lat > 90.0) {
            throw new BadRequestException("Invalid WGS84 coordinates: lng=" + lng + ", lat=" + lat);
        }
        Point point = GEOMETRY_FACTORY.createPoint(new Coordinate(lng, lat));
        point.setSRID(SRID_WGS84);
        return point;
    }

    public static ObjectNode toGeoJson(Geometry geometry) {
        if (geometry == null) return null;
        ObjectNode node = MAPPER.createObjectNode();
        if (geometry instanceof Point p) {
            node.put("type", "Point");
            ArrayNode coords = MAPPER.createArrayNode();
            coords.add(p.getX());
            coords.add(p.getY());
            node.set("coordinates", coords);
        } else if (geometry instanceof Polygon poly) {
            node.put("type", "Polygon");
            node.set("coordinates", polygonToArray(poly));
        } else if (geometry instanceof MultiPolygon mp) {
            node.put("type", "MultiPolygon");
            ArrayNode polys = MAPPER.createArrayNode();
            for (int i = 0; i < mp.getNumGeometries(); i++) {
                polys.add(polygonToArray((Polygon) mp.getGeometryN(i)));
            }
            node.set("coordinates", polys);
        } else {
            throw new IllegalArgumentException("Unsupported geometry type: " + geometry.getGeometryType());
        }
        return node;
    }

    public static double[] extractBoundingBox(Geometry geometry) {
        Envelope env = geometry.getEnvelopeInternal();
        return new double[]{env.getMinX(), env.getMinY(), env.getMaxX(), env.getMaxY()};
    }

    /**
     * Geodesic spherical-excess area approximation in Hectares for non-PostGIS fallback (e.g. H2 unit tests).
     * Production persistence uses native PostGIS ST_Area(boundary::geography) / 10000.0.
     */
    public static double computeGeodesicAreaHectares(Geometry geometry) {
        if (geometry == null || geometry.isEmpty()) return 0.0;
        double totalSqMeters = 0.0;
        for (int i = 0; i < geometry.getNumGeometries(); i++) {
            Geometry g = geometry.getGeometryN(i);
            if (g instanceof Polygon poly) {
                totalSqMeters += ringAreaSqMeters(poly.getExteriorRing().getCoordinates());
                for (int h = 0; h < poly.getNumInteriorRing(); h++) {
                    totalSqMeters -= ringAreaSqMeters(poly.getInteriorRingN(h).getCoordinates());
                }
            }
        }
        return Math.max(0.0, totalSqMeters / 10_000.0);
    }

    private static double ringAreaSqMeters(Coordinate[] coords) {
        if (coords.length < 3) return 0.0;
        final double earthRadius = 6378137.0;
        double area = 0.0;
        for (int i = 0; i < coords.length - 1; i++) {
            double lon1 = Math.toRadians(coords[i].x);
            double lat1 = Math.toRadians(coords[i].y);
            double lon2 = Math.toRadians(coords[i + 1].x);
            double lat2 = Math.toRadians(coords[i + 1].y);
            area += (lon2 - lon1) * (2 + Math.sin(lat1) + Math.sin(lat2));
        }
        return Math.abs(area * earthRadius * earthRadius / 2.0);
    }

    private static Polygon buildPolygon(JsonNode polyCoords) {
        if (polyCoords == null || !polyCoords.isArray() || polyCoords.isEmpty()) {
            throw new BadRequestException("Polygon coordinates must be a non-empty array");
        }
        LinearRing shell = buildLinearRing(polyCoords.get(0));
        LinearRing[] holes = new LinearRing[Math.max(0, polyCoords.size() - 1)];
        for (int i = 1; i < polyCoords.size(); i++) {
            holes[i - 1] = buildLinearRing(polyCoords.get(i));
        }
        return GEOMETRY_FACTORY.createPolygon(shell, holes);
    }

    private static LinearRing buildLinearRing(JsonNode ringNode) {
        if (ringNode == null || !ringNode.isArray() || ringNode.size() < 4) {
            throw new BadRequestException("LinearRing must contain at least 4 coordinates");
        }
        List<Coordinate> coords = new ArrayList<>();
        for (JsonNode pt : ringNode) {
            if (!pt.isArray() || pt.size() < 2) {
                throw new BadRequestException("Coordinate must be [lng, lat]");
            }
            double lng = pt.get(0).asDouble();
            double lat = pt.get(1).asDouble();
            if (lng < -180.0 || lng > 180.0 || lat < -90.0 || lat > 90.0) {
                throw new BadRequestException("Coordinate out of WGS84 bounds: [" + lng + ", " + lat + "]");
            }
            coords.add(new Coordinate(lng, lat));
        }
        if (!coords.get(0).equals2D(coords.get(coords.size() - 1))) {
            coords.add(coords.get(0));
        }
        return GEOMETRY_FACTORY.createLinearRing(coords.toArray(new Coordinate[0]));
    }

    private static ArrayNode polygonToArray(Polygon poly) {
        ArrayNode rings = MAPPER.createArrayNode();
        rings.add(ringToArray(poly.getExteriorRing()));
        for (int i = 0; i < poly.getNumInteriorRing(); i++) {
            rings.add(ringToArray(poly.getInteriorRingN(i)));
        }
        return rings;
    }

    private static ArrayNode ringToArray(LineString ring) {
        ArrayNode arr = MAPPER.createArrayNode();
        for (Coordinate c : ring.getCoordinates()) {
            ArrayNode pt = MAPPER.createArrayNode();
            pt.add(c.x);
            pt.add(c.y);
            arr.add(pt);
        }
        return arr;
    }
}
