package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminRenameCommunityDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminVerificationRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.RejectVerificationDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityVerificationService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Queue of requests for the community seal (T33). Only ADMIN: the seal affects the reputation of the brands. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminVerificationController {

    private final CommunityVerificationService service;
    private final io.github.yagogefaell.asaltamontes.community.service.CommunityModerationService moderation;

    @GetMapping("/verification-requests")
    public CursorPageDto<AdminVerificationRequestDto> queue(@AuthenticationPrincipal UserAccount actor,
                                                            @RequestParam(required = false) String before,
                                                            @RequestParam(required = false) Integer limit) {
        return service.queue(actor, before, limit);
    }

    @PostMapping("/verification-requests/{id}/approve")
    public ResponseEntity<Void> approve(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id) {
        service.approve(actor, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verification-requests/{id}/reject")
    public ResponseEntity<Void> reject(@AuthenticationPrincipal UserAccount actor, @PathVariable UUID id,
                                       @Valid @RequestBody RejectVerificationDto body) {
        service.reject(actor, id, body.note());
        return ResponseEntity.noContent().build();
    }

    /** T75 (D-077): rename a community from the panel; unlike a rename by its owner, the seal stays. */
    @PatchMapping("/communities/{slug}/name")
    public ResponseEntity<Void> rename(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                                       @Valid @RequestBody AdminRenameCommunityDto body) {
        moderation.renameByAdmin(actor, slug, body.name());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/communities/{slug}/unverify")
    public ResponseEntity<Void> unverify(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug) {
        service.unverify(actor, slug);
        return ResponseEntity.noContent().build();
    }
}
