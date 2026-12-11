package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminZoneRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneInputDto;
import io.github.yagogefaell.asaltamontes.community.service.ZoneService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The list of zones and the requests for a missing one (T82, D-064.2). Only ADMIN, like the seal. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminZoneController {

    private final ZoneService service;

    @GetMapping("/zones")
    public List<AdminZoneDto> zones(@AuthenticationPrincipal UserAccount actor) {
        return service.all(actor);
    }

    @PostMapping("/zones")
    public ResponseEntity<AdminZoneDto> create(@AuthenticationPrincipal UserAccount actor, @Valid @RequestBody ZoneInputDto body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(actor, body));
    }

    @PutMapping("/zones/{id}")
    public AdminZoneDto update(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id,
                               @Valid @RequestBody ZoneInputDto body) {
        return service.update(actor, id, body);
    }

    @DeleteMapping("/zones/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id) {
        service.delete(actor, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/zone-requests")
    public CursorPageDto<AdminZoneRequestDto> requests(@AuthenticationPrincipal UserAccount actor,
                                                       @RequestParam(required = false) String before,
                                                       @RequestParam(required = false) Integer limit) {
        return service.queue(actor, before, limit);
    }

    @PostMapping("/zone-requests/{id}/resolve")
    public ResponseEntity<Void> resolve(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id) {
        service.resolve(actor, id);
        return ResponseEntity.noContent().build();
    }
}
