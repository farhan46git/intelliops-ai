package com.intelliops.controller;

import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/api/platform")
public class PlatformHealthController {

    private final RestClient healthClient;

    public PlatformHealthController(@Value("${ml.service.url}") String mlServiceUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(2000);
        this.healthClient = RestClient.builder()
                .baseUrl(mlServiceUrl)
                .requestFactory(factory)
                .build();
    }

    @GetMapping("/health")
    public ResponseEntity<Object> getPlatformHealth() {
        Map<String, Object> result = new HashMap<>();
        result.put("backend", "UP");

        try {
            Map<?, ?> mlHealth = healthClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(Map.class);
            result.put("mlService", mlHealth != null ? mlHealth.get("status") : "UP");
            result.put("mlModelLoaded", mlHealth != null ? mlHealth.get("model_loaded") : false);
        } catch (Exception ex) {
            result.put("mlService", "DOWN");
            result.put("mlModelLoaded", false);
        }

        return ResponseEntity.ok(result);
    }
}