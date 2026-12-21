package com.ritam.geospatial;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.exception.BadRequestException;
import com.ritam.document.entity.CoordinateClassification;
import com.ritam.document.entity.ExtractedCoordinate;
import com.ritam.geospatial.dto.GeospatialDtos.GeometryValidationResult;
import com.ritam.geospatial.service.CoordinateIntelligenceEngine;
import com.ritam.geospatial.service.GeometryEngineService;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CoordinateAndGeometryUnitTest {

    private final CoordinateIntelligenceEngine coordEngine = new CoordinateIntelligenceEngine();
    private final GeometryEngineService geomEngine = new GeometryEngineService(new ObjectMapper());

    @Test
    void parsesDecimalDmsAndUtmCoordinates() {
        UUID projId = UUID.randomUUID();
        ExtractedCoordinate dec = coordEngine.parseAndNormalize(projId, "28.7041, 77.5028", null, null, null, null, null, null, "EPSG:4326", "WGS84", CoordinateClassification.PROJECT_CENTRE);
        assertThat(dec.getCoordinateFormat()).isEqualTo("DECIMAL_DEGREES");
        assertThat(dec.getLatitude()).isBetween(28.70, 28.71);

        ExtractedCoordinate dms = coordEngine.parseAndNormalize(projId, "28°42'15.0\"N, 77°30'10.0\"E", null, null, null, null, null, null, null, null, CoordinateClassification.SURVEY_POINT);
        assertThat(dms.getCoordinateFormat()).isEqualTo("DMS");
        assertThat(dms.getLatitude()).isBetween(28.70, 28.71);

        ExtractedCoordinate utm = coordEngine.parseAndNormalize(projId, "43N 744512 3177821", null, null, null, null, null, null, null, null, CoordinateClassification.PROJECT_BOUNDARY_VERTEX);
        assertThat(utm.getCoordinateFormat()).isEqualTo("UTM");
        assertThat(utm.getSourceCrs()).isEqualTo("EPSG:32643");
        assertThat(utm.getLatitude()).isBetween(28.60, 28.80);
        assertThat(utm.getLongitude()).isBetween(77.40, 77.60);
    }

    @Test
    void rejectsInvalidCoordinatesAndFlagsUnknownCrsAndDuplicates() {
        UUID projId = UUID.randomUUID();
        assertThatThrownBy(() -> coordEngine.parseAndNormalize(projId, "99.5, 77.5", null, null, null, null, null, null, null, null, null))
                .isInstanceOf(BadRequestException.class);

        ExtractedCoordinate c1 = coordEngine.parseAndNormalize(projId, "28.7041, 77.5028", null, null, null, null, null, null, null, null, null);
        assertThat(c1.getValidationWarningsJson()).anyMatch(w -> w.contains("Source CRS not explicitly specified"));

        ExtractedCoordinate c2 = coordEngine.parseAndNormalize(projId, "28.7041, 77.5028", null, null, null, null, null, null, "EPSG:4326", null, null);
        coordEngine.flagDuplicates(List.of(c1, c2));
        assertThat(c2.getValidationWarningsJson()).anyMatch(w -> w.contains("Duplicate coordinate"));
    }

    @Test
    void detectsSelfIntersectingPolygonAndProvidesRepairSuggestion() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        // Bowtie self-intersecting polygon
        var bowtie = mapper.readTree("""
                {"type":"Polygon","coordinates":[[[77.50,28.70],[77.52,28.72],[77.52,28.70],[77.50,28.72],[77.50,28.70]]]}
                """);
        Geometry g = geomEngine.parseGeoJsonAny(bowtie);
        GeometryValidationResult res = geomEngine.validateGeometry(g, "EPSG:4326", null);
        assertThat(res.valid()).isFalse();
        assertThat(res.validationStatus()).isEqualTo("INVALID");
        assertThat(res.errors()).isNotEmpty();
        assertThat(res.correctionSuggestions()).isNotEmpty();
        assertThat(res.suggestedCorrectedGeometry()).isNotNull();
    }

    @Test
    void refusesPolygonGenerationWithFewerThanThreeVertices() {
        UUID projId = UUID.randomUUID();
        ExtractedCoordinate c1 = coordEngine.parseAndNormalize(projId, "28.70, 77.50", null, null, null, null, null, null, "EPSG:4326", null, CoordinateClassification.PROJECT_BOUNDARY_VERTEX);
        assertThatThrownBy(() -> geomEngine.generateFromCoordinates(List.of(c1), "POLYGON"))
                .isInstanceOf(BadRequestException.class);
    }
}
