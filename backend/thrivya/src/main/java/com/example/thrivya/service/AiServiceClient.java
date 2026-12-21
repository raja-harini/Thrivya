package com.example.thrivya.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Internal Spring Boot -> FastAPI client.
 * Call this only after Spring has authenticated the user and checked ownership/consent.
 * Python is an inference service, not an authorization boundary.
 */
@Service
public class AiServiceClient {

    private final RestClient client;

    public AiServiceClient(
            RestClient.Builder builder,
            @Value("${thrivya.ai.base-url:http://localhost:8000}") String baseUrl,
            @Value("${thrivya.ai.connect-timeout:3s}") Duration connectTimeout,
            @Value("${thrivya.ai.read-timeout:20s}") Duration readTimeout
    ) {
        SimpleClientHttpRequestFactory requestFactory =
                new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(connectTimeout);
        requestFactory.setReadTimeout(readTimeout);

        this.client = builder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public Map health() {
        return client.get().uri("/v1/health").retrieve().body(Map.class);
    }

    public Map normalizeSkills(Map request) {
        return client.post().uri("/v1/skills/normalize").body(request).retrieve().body(Map.class);
    }

    public Map rankRoles(Map request) {
        return client.post().uri("/v1/roles/rank").body(request).retrieve().body(Map.class);
    }

    public Map analyzeAts(Map request) {
        return client.post().uri("/v1/ats/analyze").body(request).retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> analyzeGaps(Map<String, Object> request) {
        Map response = client.post()
                .uri("/v1/gaps/analyze")
                .body(request)
                .retrieve()
                .body(Map.class);
        return response == null ? null : (Map<String, Object>) response;
    }

    public Map getMarketDemand(Map request) {
        return client.post()
                .uri("/v1/market/skills-demand")
                .body(request)
                .retrieve()
                .body(Map.class);
    }

    public Map previewJobDescriptionSkills(Map request) {
        return client.post()
                .uri("/v1/jobs/skills/preview")
                .body(request)
                .retrieve()
                .body(Map.class);
    }

    public Map classifyResume(Map request) {
        return client.post().uri("/v1/resume/classify").body(request).retrieve().body(Map.class);
    }
}
