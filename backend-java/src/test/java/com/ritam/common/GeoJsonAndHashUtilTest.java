package com.ritam.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.exception.BadRequestException;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.common.util.Sha256Util;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeoJsonAndHashUtilTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesPolygonToMultiPolygonAndComputesGeodesicArea() throws Exception {
        var node = mapper.readTree("""
                {
                  "type": "Polygon",
                  "coordinates": [[[77.50, 28.70], [77.51, 28.70], [77.51, 28.71], [77.50, 28.71], [77.50, 28.70]]]
                }
                """);
        MultiPolygon mp = GeoJsonUtil.parseMultiPolygon(node);
        assertThat(mp.getSRID()).isEqualTo(4326);
        assertThat(GeoJsonUtil.computeGeodesicAreaHectares(mp)).isGreaterThan(90.0);
        assertThat(GeoJsonUtil.toGeoJson(mp).get("type").asText()).isEqualTo("MultiPolygon");
    }

    @Test
    void rejectsOutOfBoundsCoordinates() throws Exception {
        var node = mapper.readTree("""
                {
                  "type": "Polygon",
                  "coordinates": [[[200.0, 28.70], [77.51, 28.70], [77.51, 28.71], [200.0, 28.70]]]
                }
                """);
        assertThatThrownBy(() -> GeoJsonUtil.parseMultiPolygon(node))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void computesDeterministicSha256Hex() {
        String h1 = Sha256Util.sha256Hex("ritam-evidence");
        String h2 = Sha256Util.sha256Hex("ritam-evidence");
        assertThat(h1).hasSize(64).isEqualTo(h2);
    }
}
