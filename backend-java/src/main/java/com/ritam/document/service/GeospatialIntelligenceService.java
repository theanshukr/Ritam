package com.ritam.document.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.document.entity.*;
import com.ritam.document.repository.ExtractedCoordinateRepository;
import com.ritam.document.repository.ProjectGeometryReviewRepository;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class GeospatialIntelligenceService {

    private static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), 4326);
    private static final Pattern DECIMAL_PAIR = Pattern.compile(
            "(\\d{1,2}\\.\\d{3,8})\\s*°?\\s*([NS])?[,\\s;/]+(\\d{1,3}\\.\\d{3,8})\\s*°?\\s*([EW])?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DMS_PAIR = Pattern.compile(
            "(\\d{1,2})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]?\\s*([NS])[,\\s;/]+(\\d{1,3})°\\s*(\\d{1,2})['′]\\s*(\\d{1,2}(?:\\.\\d+)?)[\"″]?\\s*([EW])",
            Pattern.CASE_INSENSITIVE);

    private final ExtractedCoordinateRepository coordinateRepository;
    private final ProjectGeometryReviewRepository geometryReviewRepository;

    @Transactional
    public List<ExtractedCoordinate> extractValidateAndStructure(
            ProjectDocument document,
            DocumentExtraction extraction,
            List<DocumentPage> pages,
            JsonNode qwenResult) {

        coordinateRepository.deleteByDocumentId(document.getId());
        List<ExtractedCoordinate> candidates = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // 1. Candidate coordinates from Qwen structured JSON
        JsonNode geoNode = qwenResult != null ? qwenResult.path("geography") : null;
        String docCrs = geoNode != null && !geoNode.path("coordinate_reference_system").isMissingNode()
                ? geoNode.path("coordinate_reference_system").asText(null) : null;
        String docDatum = geoNode != null && !geoNode.path("datum").isMissingNode()
                ? geoNode.path("datum").asText(null) : null;

        if (geoNode != null && geoNode.has("coordinates") && geoNode.get("coordinates").isArray()) {
            for (JsonNode c : geoNode.get("coordinates")) {
                Double lat = c.hasNonNull("latitude") ? c.get("latitude").asDouble() : null;
                Double lng = c.hasNonNull("longitude") ? c.get("longitude").asDouble() : null;
                Double easting = c.hasNonNull("easting") ? c.get("easting").asDouble() : null;
                Double northing = c.hasNonNull("northing") ? c.get("northing").asDouble() : null;
                String crs = c.hasNonNull("source_crs") ? c.get("source_crs").asText() : docCrs;
                String datum = c.hasNonNull("datum") ? c.get("datum").asText() : docDatum;
                String format = c.hasNonNull("coordinate_format") ? c.get("coordinate_format").asText() : "DECIMAL_DEGREES";
                int page = c.hasNonNull("source_page") ? c.get("source_page").asInt() : 1;
                String sourceText = c.path("source_text").asText("");
                String rawText = c.path("raw_coordinate_text").asText(sourceText);
                CoordinateClassification classification = parseClassification(c.path("classification").asText("UNKNOWN"));

                ExtractedCoordinate coord = buildValidatedCoordinate(
                        document.getId(), extraction.getId(), rawText, lat, lng, easting, northing,
                        crs, datum, format, classification, page, sourceText);
                String key = coord.getLatitude() + "," + coord.getLongitude() + "," + coord.getEasting() + "," + coord.getNorthing();
                if (seen.add(key)) {
                    candidates.add(coord);
                }
            }
        }

        // 2. Deterministic regex scan across PDF pages (tables + paragraphs) for DMS & Decimal Degrees
        for (DocumentPage page : pages) {
            String text = page.getNormalizedText();
            if (text == null || text.isBlank()) continue;

            Matcher dms = DMS_PAIR.matcher(text);
            while (dms.find()) {
                double lat = dmsToDecimal(dms.group(1), dms.group(2), dms.group(3), dms.group(4));
                double lng = dmsToDecimal(dms.group(5), dms.group(6), dms.group(7), dms.group(8));
                String key = String.format(Locale.US, "%.6f,%.6f", lat, lng);
                if (seen.add(key)) {
                    candidates.add(buildValidatedCoordinate(
                            document.getId(), extraction.getId(), dms.group(0), lat, lng, null, null,
                            docCrs != null ? docCrs : "EPSG:4326", docDatum != null ? docDatum : "WGS84",
                            "DMS", inferClassification(dms.group(0), text, dms.start()), page.getPageNumber(),
                            snippetAround(text, dms.start(), dms.end())));
                }
            }

            Matcher dec = DECIMAL_PAIR.matcher(text);
            while (dec.find()) {
                double lat = Double.parseDouble(dec.group(1));
                double lng = Double.parseDouble(dec.group(3));
                if ("S".equalsIgnoreCase(dec.group(2))) lat = -lat;
                if ("W".equalsIgnoreCase(dec.group(4))) lng = -lng;
                String key = String.format(Locale.US, "%.6f,%.6f", lat, lng);
                if (seen.add(key)) {
                    candidates.add(buildValidatedCoordinate(
                            document.getId(), extraction.getId(), dec.group(0), lat, lng, null, null,
                            docCrs, docDatum, "DECIMAL_DEGREES",
                            inferClassification(dec.group(0), text, dec.start()), page.getPageNumber(),
                            snippetAround(text, dec.start(), dec.end())));
                }
            }
        }

        List<ExtractedCoordinate> saved = coordinateRepository.saveAll(candidates);
        createGeometryReview(document, saved, docCrs);
        return saved;
    }

    private void createGeometryReview(ProjectDocument document, List<ExtractedCoordinate> coords, String docCrs) {
        List<String> warnings = new ArrayList<>();
        List<ExtractedCoordinate> boundaryVertices = coords.stream()
                .filter(c -> c.getNormalizedPoint() != null)
                .filter(c -> c.getClassification() == CoordinateClassification.PROJECT_BOUNDARY_VERTEX
                        || c.getClassification() == CoordinateClassification.FOREST_BOUNDARY)
                .toList();

        MultiPolygon candidatePoly = null;
        if (boundaryVertices.size() >= 3) {
            List<Coordinate> ringCoords = new ArrayList<>();
            for (ExtractedCoordinate v : boundaryVertices) {
                ringCoords.add(new Coordinate(v.getLongitude(), v.getLatitude()));
            }
            if (!ringCoords.get(0).equals2D(ringCoords.get(ringCoords.size() - 1))) {
                ringCoords.add(ringCoords.get(0));
            }
            if (ringCoords.size() >= 4) {
                try {
                    LinearRing ring = FACTORY.createLinearRing(ringCoords.toArray(new Coordinate[0]));
                    Polygon poly = FACTORY.createPolygon(ring);
                    if (poly.isValid()) {
                        candidatePoly = FACTORY.createMultiPolygon(new Polygon[]{poly});
                        candidatePoly.setSRID(4326);
                    } else {
                        warnings.add("Generated boundary polygon has invalid topology (self-intersection); manual drawing required.");
                    }
                } catch (Exception ex) {
                    warnings.add("Could not form valid polygon from boundary vertices: " + ex.getMessage());
                }
            }
        } else if (coords.isEmpty()) {
            warnings.add("No coordinates were extracted from the document; manual boundary entry or KML/GeoJSON upload required.");
        } else {
            warnings.add("Insufficient boundary vertices (" + boundaryVertices.size() + " found, minimum 3 required). Candidate points require human review.");
        }

        if (docCrs == null || docCrs.isBlank()) {
            warnings.add("Coordinate Reference System (CRS) was not explicitly stated in the document; flagged for manual verification.");
        }

        geometryReviewRepository.save(ProjectGeometryReview.builder()
                .documentId(document.getId())
                .projectId(document.getProjectId())
                .organizationId(document.getOrganizationId())
                .generatedGeometry(candidatePoly)
                .sourceCrs(docCrs != null ? docCrs : "AMBIGUOUS")
                .validationWarningsJson(warnings)
                .reviewStatus("PENDING_REVIEW")
                .build());
    }

    private ExtractedCoordinate buildValidatedCoordinate(
            UUID docId, UUID extractionId, String rawText,
            Double lat, Double lng, Double easting, Double northing,
            String crs, String datum, String format,
            CoordinateClassification classification, int page, String sourceText) {

        List<String> warnings = new ArrayList<>();
        Point point = null;

        if (lat != null && lng != null) {
            if (lat < -90.0 || lat > 90.0 || lng < -180.0 || lng > 180.0) {
                warnings.add("Latitude/longitude out of valid WGS84 bounds.");
            } else {
                point = GeoJsonUtil.createPoint(lng, lat);
            }
        } else if (easting != null && northing != null) {
            warnings.add("Projected Easting/Northing coordinates require explicit UTM zone/CRS confirmation before spatial normalization.");
        } else {
            warnings.add("Incomplete coordinate pair.");
        }

        if (crs == null || crs.isBlank()) {
            warnings.add("CRS not explicitly documented.");
        }

        return ExtractedCoordinate.builder()
                .documentId(docId)
                .extractionId(extractionId)
                .rawCoordinateText(rawText)
                .latitude(lat)
                .longitude(lng)
                .easting(easting)
                .northing(northing)
                .sourceCrs(crs)
                .datum(datum)
                .coordinateFormat(format)
                .classification(classification)
                .sourcePage(page)
                .sourceText(sourceText)
                .validationWarningsJson(warnings)
                .normalizedPoint(point)
                .reviewStatus("PENDING_REVIEW")
                .build();
    }

    private CoordinateClassification parseClassification(String raw) {
        if (raw == null || raw.isBlank()) return CoordinateClassification.UNKNOWN;
        try {
            return CoordinateClassification.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return CoordinateClassification.UNKNOWN;
        }
    }

    private CoordinateClassification inferClassification(String match, String text, int index) {
        String ctx = snippetAround(text, index, index + match.length()).toLowerCase();
        if (ctx.contains("boundary") || ctx.contains("corner") || ctx.contains("pillar") || ctx.contains("vertex")) {
            return CoordinateClassification.PROJECT_BOUNDARY_VERTEX;
        }
        if (ctx.contains("plantation") || ctx.contains("afforestation")) {
            return CoordinateClassification.PLANTATION_LOCATION;
        }
        if (ctx.contains("felling") || ctx.contains("tree")) {
            return CoordinateClassification.TREE_FELLING_ZONE;
        }
        if (ctx.contains("forest") || ctx.contains("diversion")) {
            return CoordinateClassification.FOREST_BOUNDARY;
        }
        if (ctx.contains("survey")) {
            return CoordinateClassification.SURVEY_POINT;
        }
        if (ctx.contains("centre") || ctx.contains("center") || ctx.contains("centroid")) {
            return CoordinateClassification.PROJECT_CENTRE;
        }
        return CoordinateClassification.UNKNOWN;
    }

    private double dmsToDecimal(String d, String m, String s, String dir) {
        double val = Double.parseDouble(d) + Double.parseDouble(m) / 60.0 + Double.parseDouble(s) / 3600.0;
        if ("S".equalsIgnoreCase(dir) || "W".equalsIgnoreCase(dir)) {
            val = -val;
        }
        return Math.round(val * 1_000_000.0) / 1_000_000.0;
    }

    private String snippetAround(String text, int start, int end) {
        int s = Math.max(0, start - 60);
        int e = Math.min(text.length(), end + 60);
        return text.substring(s, e).replaceAll("\\s+", " ").trim();
    }
}
