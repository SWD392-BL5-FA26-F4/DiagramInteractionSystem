package com.dics.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Trivial liveness endpoint so the skeleton can be verified end-to-end
 * (also used by Docker healthchecks / nginx upstream checks).
 * Returns exactly {@code {"status":"OK"}}.
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "OK");
    }
}
