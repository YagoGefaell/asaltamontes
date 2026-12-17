package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.service.AdminPostMarkService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/** V-6 (T69c, D-052.13): the hand mark «Duplica una quedada» on a post. Only ADMIN. */
@RestController
@RequestMapping("/api/admin/posts/{postId}/duplicates-event")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminPostController {

    private final AdminPostMarkService service;

    @PutMapping
    public ResponseEntity<Void> mark(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID postId) {
        service.markDuplicatesEvent(actor, postId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID postId) {
        service.clearDuplicatesEvent(actor, postId);
        return ResponseEntity.noContent().build();
    }
}
