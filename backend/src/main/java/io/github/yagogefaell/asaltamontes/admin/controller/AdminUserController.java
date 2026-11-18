package io.github.yagogefaell.asaltamontes.admin.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserDetailDto;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserSummaryDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminReportService;
import io.github.yagogefaell.asaltamontes.admin.service.AdminUserDirectoryService;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/** Account actions of the moderation panel (T23c2), staff only; and the user directory (T46b), ADMIN only. */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminReportService service;
    private final AdminUserDirectoryService directory;

    /** The method-level rule replaces the class-level one: the directory is for ADMIN only, a MODERATOR gets 403. */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CursorPageDto<AdminUserSummaryDto>> list(@RequestParam(required = false) String q,
                                                                   @RequestParam(required = false) String status,
                                                                   @RequestParam(required = false) String cursor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(directory.list(q, status, cursor));
    }

    @GetMapping("/{username}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminUserDetailDto> detail(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(directory.detail(actor, username));
    }

    @PostMapping("/{username}/unsuspend")
    public ResponseEntity<Void> unsuspend(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        service.unsuspend(actor, username);
        return ResponseEntity.noContent().build();
    }
}
