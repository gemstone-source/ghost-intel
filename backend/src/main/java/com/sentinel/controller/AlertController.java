package com.sentinel.controller;

import com.sentinel.model.dto.AlertDto;
import com.sentinel.service.AlertService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * REST API for Alerts — list history, acknowledge, and send test alerts.
 * All endpoints sit under {@code /api/alerts} and require API-key auth.
 */
@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private static final Logger log = LoggerFactory.getLogger(AlertController.class);

    private final AlertService alertService;

    public AlertController(AlertService alertService) {
        this.alertService = alertService;
    }

    @GetMapping
    public ResponseEntity<List<AlertDto>> listAlerts(
            @RequestParam(required = false) String type,
            @RequestParam(required = false, defaultValue = "false") boolean unacknowledgedOnly) {
        List<AlertDto> alerts = alertService.getAllAlerts();
        if (type != null && !type.isBlank()) {
            alerts = alerts.stream().filter(a -> type.equals(a.type())).toList();
        }
        if (unacknowledgedOnly) {
            alerts = alerts.stream().filter(a -> !a.acknowledged()).toList();
        }
        return ResponseEntity.ok()
            .header("Cache-Control", "no-store, no-cache, must-revalidate")
            .body(alerts);
    }

    @PostMapping("/{id}/acknowledge")
    public ResponseEntity<Map<String, Object>> acknowledge(@PathVariable String id) {
        boolean success = alertService.acknowledgeAlert(id);
        return ResponseEntity.ok(Map.of("acknowledged", success));
    }

    @PostMapping("/acknowledge-all")
    public ResponseEntity<Map<String, Object>> acknowledgeAll() {
        boolean success = alertService.acknowledgeAll();
        return ResponseEntity.ok(Map.of("acknowledged", success));
    }

    @PostMapping("/test")
    public ResponseEntity<Map<String, Object>> testAlert() {
        log.info("Test alert triggered");
        boolean fired = alertService.testAlert();
        return ResponseEntity.ok(Map.of("status", fired ? "sent" : "failed", "fired", fired));
    }
}