package com.ritam.satellite.provider;

import com.ritam.satellite.entity.SatelliteMission;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface SatelliteDataProvider {

    record DiscoveredScene(
            String sceneId,
            SatelliteMission mission,
            String acquisitionDate,
            String processingLevel,
            Double cloudCoverPct,
            String polarization,
            Double spatialResolutionM,
            List<String> availableBands,
            String accessUrl
    ) {}

    record AcquiredProduct(
            String assetType,
            byte[] payload,
            String contentType,
            double resolutionM,
            Map<String, Object> statistics,
            Map<String, Object> processingParams
    ) {}

    SatelliteMission mission();

    String providerName();

    List<DiscoveredScene> search(double[] bbox, LocalDate startDate, LocalDate endDate, double maxCloudCover);

    AcquiredProduct acquireAndProcess(String sceneId, double[] bbox, LocalDate obsDate, double maxCloudCover);
}
