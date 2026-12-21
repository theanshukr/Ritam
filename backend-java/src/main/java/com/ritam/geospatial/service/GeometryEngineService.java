package com.ritam.geospatial.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.document.entity.CoordinateClassification;
import com.ritam.document.entity.ExtractedCoordinate;
import com.ritam.geospatial.dto.GeospatialDtos.GeometryValidationResult;
import com.ritam.project.entity.Project;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.*;
import org.locationtech.jts.operation.valid.IsValidOp;
import org.locationtech.jts.operation.valid.TopologyValidationError;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@RequiredArgsConstructor
public class GeometryEngineService {

    private static final int MAX_KMZ_KML_BYTES = 10 * 1024 * 1024;
    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);
    private final ObjectMapper objectMapper;

    public Geometry parseGeoJsonAny(JsonNode node) {
        if (node == null || !node.has("type")) {
            throw new BadRequestException("Invalid GeoJSON: missing 'type'");
        }
        String type = node.get("type").asText();
        return switch (type) {
            case "Feature" -> parseGeoJsonAny(node.get("geometry"));
            case "FeatureCollection" -> {
                JsonNode features = node.get("features");
                if (features == null || !features.isArray() || features.isEmpty()) {
                    throw new BadRequestException("GeoJSON FeatureCollection contains no features");
                }
                List<Polygon> polys = new ArrayList<>();
                Geometry first = null;
                for (JsonNode f : features) {
                    Geometry g = parseGeoJsonAny(f);
                    if (first == null) first = g;
                    if (g instanceof Polygon p) polys.add(p);
                    else if (g instanceof MultiPolygon mp) {
                        for (int i = 0; i < mp.getNumGeometries(); i++) polys.add((Polygon) mp.getGeometryN(i));
                    }
                }
                if (!polys.isEmpty()) {
                    MultiPolygon mp = FACTORY.createMultiPolygon(polys.toArray(new Polygon[0]));
                    mp.setSRID(4326);
                    yield mp;
                }
                yield first;
            }
            case "Polygon", "MultiPolygon" -> parseLenientPolygonOrMultiPolygon(node);
            case "Point" -> {
                JsonNode c = node.get("coordinates");
                yield GeoJsonUtil.createPoint(c.get(0).asDouble(), c.get(1).asDouble());
            }
            case "MultiPoint" -> {
                List<Point> pts = new ArrayList<>();
                for (JsonNode c : node.get("coordinates")) {
                    pts.add(GeoJsonUtil.createPoint(c.get(0).asDouble(), c.get(1).asDouble()));
                }
                MultiPoint mp = FACTORY.createMultiPoint(pts.toArray(new Point[0]));
                mp.setSRID(4326);
                yield mp;
            }
            case "LineString" -> {
                List<Coordinate> coords = new ArrayList<>();
                for (JsonNode c : node.get("coordinates")) {
                    coords.add(new Coordinate(c.get(0).asDouble(), c.get(1).asDouble()));
                }
                LineString ls = FACTORY.createLineString(coords.toArray(new Coordinate[0]));
                ls.setSRID(4326);
                yield ls;
            }
            default -> throw new BadRequestException("Unsupported GeoJSON type: " + type);
        };
    }

    public Geometry parseGeoJsonBytes(byte[] bytes) {
        try {
            JsonNode root = objectMapper.readTree(bytes);
            return parseGeoJsonAny(root);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Failed to parse GeoJSON file: " + ex.getMessage());
        }
    }

    public Geometry parseKmlBytes(byte[] kmlBytes) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
            dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            dbf.setExpandEntityReferences(false);
            dbf.setNamespaceAware(false);
            Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(kmlBytes));

            List<Polygon> polygons = new ArrayList<>();
            NodeList polyNodes = doc.getElementsByTagName("Polygon");
            for (int i = 0; i < polyNodes.getLength(); i++) {
                Element polyEl = (Element) polyNodes.item(i);
                NodeList outerList = polyEl.getElementsByTagName("outerBoundaryIs");
                if (outerList.getLength() > 0) {
                    Element outer = (Element) outerList.item(0);
                    Coordinate[] shellCoords = parseKmlCoordinates(outer);
                    LinearRing shell = FACTORY.createLinearRing(ensureClosed(shellCoords));
                    polygons.add(FACTORY.createPolygon(shell));
                }
            }
            if (!polygons.isEmpty()) {
                MultiPolygon mp = FACTORY.createMultiPolygon(polygons.toArray(new Polygon[0]));
                mp.setSRID(4326);
                return mp;
            }

            NodeList lineNodes = doc.getElementsByTagName("LineString");
            if (lineNodes.getLength() > 0) {
                Coordinate[] coords = parseKmlCoordinates((Element) lineNodes.item(0));
                LineString ls = FACTORY.createLineString(coords);
                ls.setSRID(4326);
                return ls;
            }

            NodeList pointNodes = doc.getElementsByTagName("Point");
            if (pointNodes.getLength() > 0) {
                Coordinate[] coords = parseKmlCoordinates((Element) pointNodes.item(0));
                if (coords.length > 0) {
                    Point p = FACTORY.createPoint(coords[0]);
                    p.setSRID(4326);
                    return p;
                }
            }
            throw new BadRequestException("KML contains no supported Polygon, LineString, or Point geometries");
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Failed to parse KML file: " + ex.getMessage());
        }
    }

    public Geometry parseKmzBytes(byte[] kmzBytes) {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(kmzBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory() && entry.getName().toLowerCase().endsWith(".kml")) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int totalRead = 0;
                    int read;
                    while ((read = zis.read(buffer)) != -1) {
                        totalRead += read;
                        if (totalRead > MAX_KMZ_KML_BYTES) {
                            throw new BadRequestException("KMZ .kml entry exceeds maximum allowed uncompressed size (10 MB)");
                        }
                        baos.write(buffer, 0, read);
                    }
                    return parseKmlBytes(baos.toByteArray());
                }
            }
            throw new BadRequestException("KMZ archive does not contain a .kml entry");
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Failed to parse KMZ archive: " + ex.getMessage());
        }
    }

    public Geometry generateFromCoordinates(List<ExtractedCoordinate> coords, String requestedType) {
        List<ExtractedCoordinate> validPoints = coords.stream()
                .filter(c -> c.getNormalizedPoint() != null)
                .toList();

        if (validPoints.isEmpty()) {
            throw new BadRequestException("No valid WGS84 coordinates available to generate geometry");
        }

        String target = requestedType != null ? requestedType.trim().toUpperCase() : "POLYGON";
        if ("POINT".equals(target)) {
            return validPoints.get(0).getNormalizedPoint();
        }
        if ("MULTIPOINT".equals(target)) {
            MultiPoint mp = FACTORY.createMultiPoint(validPoints.stream().map(ExtractedCoordinate::getNormalizedPoint).toArray(Point[]::new));
            mp.setSRID(4326);
            return mp;
        }
        if ("LINESTRING".equals(target)) {
            if (validPoints.size() < 2) {
                throw new BadRequestException("LineString generation requires at least 2 coordinates");
            }
            LineString ls = FACTORY.createLineString(validPoints.stream()
                    .map(c -> new Coordinate(c.getLongitude(), c.getLatitude()))
                    .toArray(Coordinate[]::new));
            ls.setSRID(4326);
            return ls;
        }

        // POLYGON / MULTIPOLYGON: never connect unrelated coordinates; strictly require boundary/forest/survey vertices
        List<ExtractedCoordinate> boundary = validPoints.stream()
                .filter(c -> c.getClassification() == CoordinateClassification.PROJECT_BOUNDARY_VERTEX
                        || c.getClassification() == CoordinateClassification.FOREST_BOUNDARY
                        || c.getClassification() == CoordinateClassification.SURVEY_POINT)
                .toList();
        if (boundary.size() < 3) {
            throw new BadRequestException("Polygon generation requires at least 3 distinct boundary vertices (found " + boundary.size() + ")");
        }

        Coordinate[] raw = boundary.stream()
                .map(c -> new Coordinate(c.getLongitude(), c.getLatitude()))
                .toArray(Coordinate[]::new);
        LinearRing ring = FACTORY.createLinearRing(ensureClosed(raw));
        Polygon poly = FACTORY.createPolygon(ring);
        MultiPolygon mp = FACTORY.createMultiPolygon(new Polygon[]{poly});
        mp.setSRID(4326);
        return mp;
    }

    public GeometryValidationResult validateGeometry(Geometry geom, String sourceCrs, Project existingProject) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();
        Geometry suggestedFix = null;

        if (geom == null || geom.isEmpty()) {
            errors.add("Geometry is empty.");
            return new GeometryValidationResult(false, "INVALID", "NONE", 0.0, errors, warnings, suggestions, null);
        }

        if (sourceCrs == null || sourceCrs.isBlank() || "AMBIGUOUS".equalsIgnoreCase(sourceCrs)) {
            warnings.add("Source CRS is unspecified or ambiguous; verify coordinates before approval.");
        }

        // Coordinate bounds & duplicate consecutive vertex checks
        Coordinate[] all = geom.getCoordinates();
        for (int i = 0; i < all.length; i++) {
            Coordinate c = all[i];
            if (c.x < -180.0 || c.x > 180.0 || c.y < -90.0 || c.y > 90.0) {
                errors.add("Coordinate out of WGS84 bounds at vertex " + i + ": [" + c.x + ", " + c.y + "]");
            }
            if (i > 0 && i < all.length - 1 && c.equals2D(all[i - 1])) {
                warnings.add("Duplicate consecutive vertex detected at index " + i);
            }
        }

        // Topology / Self-intersection check
        IsValidOp validOp = new IsValidOp(geom);
        if (!validOp.isValid()) {
            TopologyValidationError err = validOp.getValidationError();
            errors.add("Invalid geometry topology (" + err.getMessage() + ")");
            suggestions.add("Apply topological repair (buffer(0)) or re-order self-intersecting vertices.");
            try {
                Geometry repaired = geom.buffer(0);
                if (repaired != null && !repaired.isEmpty() && repaired.isValid()) {
                    suggestedFix = repaired;
                }
            } catch (Exception ignored) {}
        }

        // Overlap check against existing approved project boundary
        if (existingProject != null && existingProject.getBoundary() != null && !existingProject.getBoundary().isEmpty() && validOp.isValid()) {
            try {
                if (existingProject.getBoundary().intersects(geom)) {
                    warnings.add("Candidate geometry overlaps with existing project boundary.");
                }
            } catch (Exception ignored) {}
        }

        double areaHa = GeoJsonUtil.computeGeodesicAreaHectares(geom);
        if ((geom instanceof Polygon || geom instanceof MultiPolygon) && areaHa <= 0.0) {
            errors.add("Polygon area must be greater than 0 hectares.");
        }

        String status = !errors.isEmpty() ? "INVALID" : (!warnings.isEmpty() ? "WARNING" : "VALID");
        return new GeometryValidationResult(
                errors.isEmpty(),
                status,
                geom.getGeometryType(),
                Math.round(areaHa * 10000.0) / 10000.0,
                errors,
                warnings,
                suggestions,
                suggestedFix != null ? GeoJsonUtil.toGeoJson(suggestedFix) : null
        );
    }

    /**
     * Parses Polygon/MultiPolygon without throwing immediately on self-intersection so validateGeometry() can inspect & suggest repairs.
     */
    private Geometry parseLenientPolygonOrMultiPolygon(JsonNode node) {
        String type = node.get("type").asText();
        JsonNode coords = node.get("coordinates");
        if ("Polygon".equalsIgnoreCase(type)) {
            return buildLenientPolygon(coords);
        }
        List<Polygon> polys = new ArrayList<>();
        for (JsonNode p : coords) {
            polys.add(buildLenientPolygon(p));
        }
        MultiPolygon mp = FACTORY.createMultiPolygon(polys.toArray(new Polygon[0]));
        mp.setSRID(4326);
        return mp;
    }

    private Polygon buildLenientPolygon(JsonNode polyCoords) {
        if (polyCoords == null || !polyCoords.isArray() || polyCoords.isEmpty()) {
            throw new BadRequestException("Polygon coordinates must be non-empty");
        }
        LinearRing shell = buildLenientRing(polyCoords.get(0));
        LinearRing[] holes = new LinearRing[Math.max(0, polyCoords.size() - 1)];
        for (int i = 1; i < polyCoords.size(); i++) {
            holes[i - 1] = buildLenientRing(polyCoords.get(i));
        }
        Polygon poly = FACTORY.createPolygon(shell, holes);
        poly.setSRID(4326);
        return poly;
    }

    private LinearRing buildLenientRing(JsonNode ringNode) {
        List<Coordinate> coords = new ArrayList<>();
        for (JsonNode pt : ringNode) {
            coords.add(new Coordinate(pt.get(0).asDouble(), pt.get(1).asDouble()));
        }
        if (coords.size() < 3) {
            throw new BadRequestException("Polygon ring requires at least 3 vertices");
        }
        return FACTORY.createLinearRing(ensureClosed(coords.toArray(new Coordinate[0])));
    }

    private Coordinate[] parseKmlCoordinates(Element parent) {
        NodeList coordNodes = parent.getElementsByTagName("coordinates");
        if (coordNodes.getLength() == 0) {
            throw new BadRequestException("KML geometry missing <coordinates> element");
        }
        String text = coordNodes.item(0).getTextContent().trim();
        String[] tuples = text.split("\\s+");
        List<Coordinate> coords = new ArrayList<>();
        for (String t : tuples) {
            if (t.isBlank()) continue;
            String[] parts = t.split(",");
            if (parts.length < 2) continue;
            coords.add(new Coordinate(Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim())));
        }
        return coords.toArray(new Coordinate[0]);
    }

    private Coordinate[] ensureClosed(Coordinate[] coords) {
        if (coords.length == 0) return coords;
        if (!coords[0].equals2D(coords[coords.length - 1])) {
            Coordinate[] closed = Arrays.copyOf(coords, coords.length + 1);
            closed[coords.length] = new Coordinate(coords[0]);
            return closed;
        }
        return coords;
    }
}
