package com.ritam.db;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ritam.common.util.GeoJsonUtil;
import com.ritam.geospatial.entity.ProjectGeometry;
import com.ritam.geospatial.entity.ProjectGeometryVersion;
import com.ritam.geospatial.repository.ProjectGeometryRepository;
import com.ritam.geospatial.repository.ProjectGeometryVersionRepository;
import com.ritam.organization.entity.Organization;
import com.ritam.organization.repository.OrganizationRepository;
import com.ritam.project.entity.Project;
import com.ritam.project.repository.ProjectRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Live PostgreSQL 18 + PostGIS 3.7 integration test.
 * Run with backend-java/.env variables loaded and -Dgroups=postgres (no H2GIS profile).
 */
@Tag("postgres")
@SpringBootTest
@Transactional
class PostgresPostGisIntegrationTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectGeometryRepository geometryRepository;
    @Autowired private ProjectGeometryVersionRepository geometryVersionRepository;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void verifiesLivePostgres18PostGisFlywayAndSpatialQueries() throws Exception {
        // 1. Live PostgreSQL connection & database name
        String dbName = jdbcTemplate.queryForObject("SELECT current_database()", String.class);
        assertEquals("ritam_db", dbName);

        // 2. UUID generation
        UUID generated = jdbcTemplate.queryForObject("SELECT uuid_generate_v4()", UUID.class);
        assertNotNull(generated);

        // 3. Flyway migration status (V1-V12 all succeeded)
        Integer failedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = false", Integer.class);
        assertEquals(0, failedCount);
        Integer successCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE success = true", Integer.class);
        assertTrue(successCount != null && successCount >= 12);

        // 4. GiST spatial indexes availability
        List<Map<String, Object>> gistIndexes = jdbcTemplate.queryForList(
                "SELECT tablename, indexname FROM pg_indexes WHERE schemaname = 'public' AND indexdef ILIKE '%USING gist%'");
        assertTrue(gistIndexes.size() >= 13, "Expected >= 13 GiST spatial indexes in public schema");

        // 5. PostGIS geometry persistence, SRID 4326, and native geography ST_Area queries
        Organization org = organizationRepository.save(Organization.builder()
                .name("PG18-Test-Org-" + UUID.randomUUID().toString().substring(0, 8))
                .build());

        MultiPolygon mp = GeoJsonUtil.parseMultiPolygon(objectMapper.readTree(
                "{\"type\":\"Polygon\",\"coordinates\":[[[77.50,28.70],[77.54,28.70],[77.54,28.74],[77.50,28.74],[77.50,28.70]]]}"));

        Project project = projectRepository.saveAndFlush(Project.builder()
                .name("PG18 Spatial Test")
                .organizationId(org.getId())
                .boundary(mp)
                .areaHectares(GeoJsonUtil.computeGeodesicAreaHectares(mp))
                .build());

        Integer srid = jdbcTemplate.queryForObject(
                "SELECT ST_SRID(boundary) FROM projects WHERE id = ?", Integer.class, project.getId());
        assertEquals(4326, srid);

        Double projectAreaHa = projectRepository.computePostGisGeodeticAreaHectares(project.getId());
        assertNotNull(projectAreaHa);
        assertTrue(projectAreaHa > 1700.0 && projectAreaHa < 1760.0, "Expected ~1732.5 ha, got " + projectAreaHa);

        ProjectGeometry pg = geometryRepository.saveAndFlush(ProjectGeometry.builder()
                .projectId(project.getId())
                .organizationId(org.getId())
                .geometryType("MultiPolygon")
                .status("APPROVED")
                .approvedGeometry(mp)
                .areaHectares(projectAreaHa)
                .build());
        ProjectGeometryVersion pgv = geometryVersionRepository.saveAndFlush(ProjectGeometryVersion.builder()
                .projectGeometryId(pg.getId())
                .projectId(project.getId())
                .versionNumber(1)
                .sourceType("GEOJSON")
                .geometryData(mp)
                .areaHectares(projectAreaHa)
                .build());

        Double versionAreaHa = geometryRepository.computePostGisVersionAreaHectares(pgv.getId());
        assertNotNull(versionAreaHa);
        assertEquals(projectAreaHa, versionAreaHa, 0.01);
    }
}
