package io.github.yagogefaell.asaltamontes.admin.controller;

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

import io.github.yagogefaell.asaltamontes.admin.dto.AdminMergeCommunitiesDto;
import io.github.yagogefaell.asaltamontes.community.dto.CommunityMergePreviewDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityMergeService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** T66 (D-052.16): merge a duplicated community into another. Only ADMIN, like the seal and the rename. */
@RestController
@RequestMapping("/api/admin/communities/{keepSlug}")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCommunityMergeController {

    private final CommunityMergeService service;

    @GetMapping("/merge-preview")
    public CommunityMergePreviewDto preview(@AuthenticationPrincipal UserAccount actor, @PathVariable String keepSlug,
                                            @RequestParam String fromSlug) {
        return service.preview(actor, keepSlug, fromSlug);
    }

    @PostMapping("/merge")
    public ResponseEntity<Void> merge(@AuthenticationPrincipal UserAccount actor, @PathVariable String keepSlug,
                                      @Valid @RequestBody AdminMergeCommunitiesDto body) {
        service.merge(actor, keepSlug, body.fromSlug(), body.newName());
        return ResponseEntity.noContent().build();
    }
}
