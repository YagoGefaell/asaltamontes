package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.dto.CreateInviteDto;
import io.github.yagogefaell.asaltamontes.auth.invite.InviteService;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Invitation codes for the private demo (T25a). Only ADMIN, not MODERATOR: they decide who gets in. */
@RestController
@RequestMapping("/api/admin/invites")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminInviteController {

    private final InviteService service;

    /** The only response that ever carries the plain code. */
    @PostMapping
    public ResponseEntity<InviteService.Created> create(@AuthenticationPrincipal UserAccount actor,
                                                        @Valid @RequestBody CreateInviteDto body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(actor, body.maxUses(), body.expiresInDays(), body.note()));
    }

    @GetMapping
    public CursorPageDto<InviteService.Listed> list(@AuthenticationPrincipal UserAccount actor,
                                                    @RequestParam(required = false) String before,
                                                    @RequestParam(required = false) Integer limit) {
        return service.list(actor, before, limit);
    }

    @PostMapping("/{id}/revoke")
    public ResponseEntity<Void> revoke(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id) {
        service.revoke(actor, id);
        return ResponseEntity.noContent().build();
    }
}
