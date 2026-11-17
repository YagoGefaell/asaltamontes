package io.github.yagogefaell.asaltamontes.admin.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminStatsDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminStatsService;
import lombok.RequiredArgsConstructor;

/** Service status for the administration panel (T46a). Only ADMIN (the hidden STAFF account included), not MODERATOR. */
@RestController
@RequestMapping("/api/admin/stats")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminStatsController {

    private final AdminStatsService service;

    @GetMapping
    public ResponseEntity<AdminStatsDto> stats() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.stats());
    }
}
