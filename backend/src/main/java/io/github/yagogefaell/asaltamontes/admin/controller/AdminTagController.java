package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.event.dto.AdminTagDto;
import io.github.yagogefaell.asaltamontes.event.dto.TagInputDto;
import io.github.yagogefaell.asaltamontes.event.service.TagService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * The list of event tags (T84, D-066.6). Only ADMIN, like the zones. A tag is never deleted: deactivated, it can no longer
 * be chosen and the events that have it stop showing it.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminTagController {

    private final TagService service;

    @GetMapping("/event-tags")
    public List<AdminTagDto> tags(@AuthenticationPrincipal UserAccount actor) {
        return service.all(actor);
    }

    @PostMapping("/event-tags")
    public ResponseEntity<AdminTagDto> create(@AuthenticationPrincipal UserAccount actor, @Valid @RequestBody TagInputDto body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(actor, body));
    }

    @PutMapping("/event-tags/{slug}")
    public AdminTagDto update(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                              @Valid @RequestBody TagInputDto body) {
        return service.update(actor, slug, body);
    }
}
