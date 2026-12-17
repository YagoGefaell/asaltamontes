package io.github.yagogefaell.asaltamontes.admin.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminMetricsDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminMetricsService;
import lombok.RequiredArgsConstructor;

/** «Métricas» of the panel (T69c). Only ADMIN (the hidden STAFF account included), not MODERATOR. */
@RestController
@RequestMapping("/api/admin/metrics")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminMetricsController {

    private final AdminMetricsService service;

    @GetMapping
    public ResponseEntity<AdminMetricsDto> metrics() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.metrics());
    }
}
