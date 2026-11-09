package com.sentinel.controller;

import com.sentinel.model.dto.DashboardOverview;
import com.sentinel.service.DashboardService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private static final Logger log = LoggerFactory.getLogger(DashboardController.class);

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/overview")
    public ResponseEntity<DashboardOverview> getOverview() {
        log.debug("Fetching dashboard overview");
        DashboardOverview overview = dashboardService.getOverview();
        if (overview == null) {
            log.warn("Dashboard service returned null overview");
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(overview);
    }
}