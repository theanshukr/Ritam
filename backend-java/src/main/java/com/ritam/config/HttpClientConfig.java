package com.ritam.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class HttpClientConfig {

    @Bean
    public RestClient copernicusRestClient(RitamProperties properties) {
        int connectSec = properties.getCopernicus().getTimeoutSeconds();
        int readSec = Math.max(connectSec, properties.getAi().getQwenTimeoutSeconds());
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(connectSec))
                .build();
        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readSec));
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    @Bean
    public RestTemplate restTemplate(RitamProperties properties) {
        int connectSec = properties.getCopernicus().getTimeoutSeconds();
        int readSec = Math.max(connectSec, properties.getAi().getQwenTimeoutSeconds());
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(connectSec))
                .build();
        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readSec));
        return new RestTemplate(factory);
    }
}
