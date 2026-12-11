package io.github.yagogefaell.asaltamontes.admin.controller;

import org.springframework.http.CacheControl;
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

import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserDetailDto;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserSearchDto;
import io.github.yagogefaell.asaltamontes.admin.dto.AdminUserSummaryDto;
import io.github.yagogefaell.asaltamontes.admin.dto.SuspendUserDto;
import io.github.yagogefaell.asaltamontes.admin.service.AdminReportService;
import io.github.yagogefaell.asaltamontes.admin.service.AdminUserDirectoryService;
import io.github.yagogefaell.asaltamontes.admin.service.AdminUserVerificationService;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** Account actions of the moderation panel (T23c2), staff only; and the user directory (T46b), ADMIN only. */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminReportService service;
    private final AdminUserDirectoryService directory;
    private final AdminUserVerificationService verification;

    /**
     * The method-level rule replaces the class-level one: the directory is for ADMIN only, a MODERATOR gets 403. No
     * search text here: a GET query string ends up in the proxy access logs (D-044). Searching is {@link #search}.
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CursorPageDto<AdminUserSummaryDto>> list(@RequestParam(required = false) String status,
                                                                   @RequestParam(required = false) String cursor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(directory.list(null, status, cursor));
    }

    /** The same listing with a search text, sent in the body so it stays out of every access log (D-044). Reads nothing else. */
    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<CursorPageDto<AdminUserSummaryDto>> search(@Valid @RequestBody AdminUserSearchDto body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(directory.list(body.q(), body.status(), body.cursor()));
    }

    @GetMapping("/{username}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AdminUserDetailDto> detail(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(directory.detail(actor, username));
    }

    /** Suspends from the user detail, without a report (D-044). ADMIN only, like the detail. 204. */
    @PostMapping("/{username}/suspend")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> suspend(@AuthenticationPrincipal UserAccount actor, @PathVariable String username,
                                        @Valid @RequestBody SuspendUserDto body) {
        service.suspendAccount(actor, username, body);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{username}/unsuspend")
    public ResponseEntity<Void> unsuspend(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        service.unsuspend(actor, username);
        return ResponseEntity.noContent().build();
    }

    /** T77 (D-070): gives the ✓ to an account. ADMIN only, audited; 409 if it already has it. 204. */
    @PostMapping("/{username}/verify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> verify(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        verification.verify(actor, username);
        return ResponseEntity.noContent().build();
    }

    /** T77: takes the ✓ away. ADMIN only, audited; 409 if it does not have it. 204. */
    @PostMapping("/{username}/unverify")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> unverify(@AuthenticationPrincipal UserAccount actor, @PathVariable String username) {
        verification.unverify(actor, username);
        return ResponseEntity.noContent().build();
    }
}
