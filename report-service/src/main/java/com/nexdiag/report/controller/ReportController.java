package com.nexdiag.report.controller;

import com.nexdiag.report.model.ReportSummary;
import com.nexdiag.report.model.TestResult;
import com.nexdiag.report.service.CanoeLogParserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reports")
public class ReportController {

    private final CanoeLogParserService parser;

    public ReportController(CanoeLogParserService parser) {
        this.parser = parser;
    }

    @PostMapping(value = "/parse", consumes = "multipart/form-data")
    public ResponseEntity<?> parse(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file uploaded"));
        }
        try {
            String content = new String(file.getBytes(), StandardCharsets.UTF_8);
            List<TestResult> results = parser.parse(content);
            ReportSummary summary = new ReportSummary(file.getOriginalFilename(), results);
            return ResponseEntity.ok(summary);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("error", "Failed to read log file: " + e.getMessage()));
        }
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "service", "report-service"));
    }
}
