package com.nexdiag.caplgen.controller;

import com.nexdiag.caplgen.model.GenerateRequest;
import com.nexdiag.caplgen.model.GenerateResult;
import com.nexdiag.caplgen.model.TestCase;
import com.nexdiag.caplgen.service.CaplTemplateEngine;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/capl")
public class CaplGeneratorController {

    private final CaplTemplateEngine engine;

    public CaplGeneratorController(CaplTemplateEngine engine) {
        this.engine = engine;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generate(@RequestBody GenerateRequest request) {
        if (request.getDids() == null || request.getDids().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No DIDs provided"));
        }
        try {
            List<TestCase> cases = engine.generateTestCases(request.getConfig(), request.getDids());
            String capl = engine.renderCapl(request.getConfig(), cases);
            Map<String, Integer> breakdown = engine.breakdown(cases);
            GenerateResult result = new GenerateResult(cases, capl, breakdown);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Generation failed: " + e.getMessage()));
        }
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "service", "capl-generator-service"));
    }
}
