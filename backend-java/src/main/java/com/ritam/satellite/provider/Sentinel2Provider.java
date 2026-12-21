package com.ritam.satellite.provider;

import com.ritam.integration.copernicus.CopernicusClient;
import com.ritam.integration.copernicus.CopernicusClient.NdviStats;
import com.ritam.integration.copernicus.CopernicusClient.SceneSummary;
import com.ritam.satellite.entity.SatelliteMission;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class Sentinel2Provider implements SatelliteDataProvider {

    private final CopernicusClient copernicusClient;

    @Override
    public SatelliteMission mission() {
        return SatelliteMission.SENTINEL_2;
    }

    @Override
    public String providerName() {
        return "Copernicus CDSE Sentinel-2 L2A";
    }

    @Override
    public List<DiscoveredScene> search(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover) {
        List<SceneSummary> scenes = copernicusClient.searchScenes(bbox, startDate, endDate, maxCloudCover);
        return scenes.stream()
                .map(s -> new DiscoveredScene(
                        s.sceneId(),
                        SatelliteMission.SENTINEL_2,
                        s.acquisitionDate(),
                        "L2A",
                        s.cloudCoverPct(),
                        null,
                        10.0,
                        List.of("B02", "B03", "B04", "B08", "SCL"),
                        "https://sh.dataspace.copernicus.eu/api/v1/process/1.0.0"
                ))
                .toList();
    }

    @Override
    public AcquiredProduct acquireAndProcess(String sceneId, double[] bbox, LocalDate obsDate, double maxCloudCover) {
        LocalDate from = obsDate.minusDays(2);
        LocalDate to = obsDate.plusDays(2);
        NdviStats stats = copernicusClient.computeNdviStats(bbox, from, to, maxCloudCover);
        byte[] overlayPng = copernicusClient.fetchNdviOverlayPng(bbox, from, to, maxCloudCover, 512, 512);

        return new AcquiredProduct(
                "NDVI_RASTER",
                overlayPng,
                "image/png",
                10.0,
                Map.of(
                        "ndvi_mean", stats.ndviMean(),
                        "ndvi_min", stats.ndviMin(),
                        "ndvi_max", stats.ndviMax(),
                        "sample_count", stats.sampleCount(),
                        "formula", "(B08 - B04) / (B08 + B04)"
                ),
                Map.of(
                        "mission", "SENTINEL_2",
                        "processing_level", "L2A",
                        "max_cloud_cover", maxCloudCover,
                        "resolution_m", 10.0
                )
        );
    }
}
