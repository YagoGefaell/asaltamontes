package io.github.yagogefaell.asaltamontes.admin.controller;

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

import io.github.yagogefaell.asaltamontes.community.dto.AdminCaptainInputDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminCommunityCaptainsDto;
import io.github.yagogefaell.asaltamontes.community.dto.AdminOwnerRuleWarningDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.community.dto.ModerationLogEntryDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityCoordinatorService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** T76 (D-061, D-077): the coordinators («capitanas») of verified communities. Only ADMIN, like the seal itself. */
@RestController
@RequestMapping("/api/admin/communities")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCoordinatorController {

    private final CommunityCoordinatorService service;

    @GetMapping("/owner-rule-warnings")
    public CursorPageDto<AdminOwnerRuleWarningDto> ownerRuleWarnings(@AuthenticationPrincipal UserAccount actor,
                                                                     @RequestParam(required = false) String before,
                                                                     @RequestParam(required = false) Integer limit) {
        return service.ownerRuleWarnings(actor, before, limit);
    }

    @GetMapping("/{slug}/captains")
    public AdminCommunityCaptainsDto captains(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug) {
        return service.captains(actor, slug);
    }

    @PostMapping("/{slug}/captains")
    public ResponseEntity<Void> designate(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                                          @Valid @RequestBody AdminCaptainInputDto body) {
        service.designate(actor, slug, body.username());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{slug}/captains/{username}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                                       @PathVariable String username) {
        service.remove(actor, slug, username);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{slug}/owner")
    public ResponseEntity<Void> transferOwnership(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                                                  @Valid @RequestBody AdminCaptainInputDto body) {
        service.transferOwnership(actor, slug, body.username());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{slug}/role-log")
    public CursorPageDto<ModerationLogEntryDto> roleLog(@AuthenticationPrincipal UserAccount actor, @PathVariable String slug,
                                                        @RequestParam(required = false) String before,
                                                        @RequestParam(required = false) Integer limit) {
        return service.roleLog(actor, slug, before, limit);
    }
}
