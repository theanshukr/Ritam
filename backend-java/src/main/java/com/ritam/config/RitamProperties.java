package com.ritam.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Data
@Configuration
@ConfigurationProperties(prefix = "ritam")
public class RitamProperties {

    private SecurityProps security = new SecurityProps();
    private CorsProps cors = new CorsProps();
    private StorageProps storage = new StorageProps();
    private CopernicusProps copernicus = new CopernicusProps();
    private MonitoringProps monitoring = new MonitoringProps();
    private AiProps ai = new AiProps();

    @Data
    public static class AiProps {
        private String paddleOcrUrl = "http://127.0.0.1:8091";
        private String qwenUrl = "http://127.0.0.1:8093";
        private String rasterServiceUrl = "http://127.0.0.1:8094";
        private String visionServiceUrl = "http://127.0.0.1:8095";
        private int ocrTimeoutSeconds = 45;
        private int qwenTimeoutSeconds = 180;
        private int rasterTimeoutSeconds = 60;
        private int visionTimeoutSeconds = 90;
    }

    @Data
    public static class SecurityProps {
        private String jwtSecret;
        private long accessTokenExpirationMinutes = 30;
        private long refreshTokenExpirationDays = 7;
        private boolean allowInsecureDevSecret = false;
    }

    @Data
    public static class CorsProps {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://127.0.0.1:5173");
    }

    @Data
    public static class StorageProps {
        private String provider = "local";
        private LocalProps local = new LocalProps();
        private MinioProps minio = new MinioProps();

        @Data
        public static class LocalProps {
            private String basePath = "./storage/ritam";
        }

        @Data
        public static class MinioProps {
            private String endpoint = "http://localhost:9000";
            private String accessKey = "minioadmin";
            private String secretKey = "minioadmin";
            private String bucket = "ritam-evidence";
            private boolean secure = false;
        }
    }

    @Data
    public static class CopernicusProps {
        private String clientId = "";
        private String clientSecret = "";
        private String tokenUrl = "https://identity.dataspace.copernicus.eu/auth/realms/CDSE/protocol/openid-connect/token";
        private String baseUrl = "https://sh.dataspace.copernicus.eu";
        private int timeoutSeconds = 30;
        private int maxRetries = 3;
    }

    @Data
    public static class MonitoringProps {
        private double vegetationLossThreshold = -0.15;
        private double vegetationGainThreshold = 0.15;
        private double defaultMaxCloudCover = 20.0;
    }
}
