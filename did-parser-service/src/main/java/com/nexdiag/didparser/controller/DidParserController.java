package com.nexdiag.didparser.controller;

import com.nexdiag.didparser.model.ParseResult;
import com.nexdiag.didparser.service.CddParserService;
import com.nexdiag.didparser.service.ExcelDidParserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/dids")
public class DidParserController {

    private final ExcelDidParserService excelParser;
    private final CddParserService cddParser;

    public DidParserController(ExcelDidParserService excelParser, CddParserService cddParser) {
        this.excelParser = excelParser;
        this.cddParser = cddParser;
    }

    @PostMapping(value = "/parse-excel", consumes = "multipart/form-data")
    public ResponseEntity<?> parseExcel(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file uploaded"));
        }
        try {
            ParseResult result = excelParser.parse(file);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("error", "Failed to parse Excel file: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/parse-cdd", consumes = "multipart/form-data")
    public ResponseEntity<?> parseCdd(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file uploaded"));
        }
        try {
            ParseResult result = cddParser.parse(file);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                    .body(Map.of("error", "Failed to parse CDD file: " + e.getMessage()));
        }
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "service", "did-parser-service"));
    }
}

