package io.github.yagogefaell.asaltamontes.admin.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.feedback.domain.FeedbackStatus;
import io.github.yagogefaell.asaltamontes.feedback.dto.AdminFeedbackDto;
import io.github.yagogefaell.asaltamontes.feedback.service.FeedbackService;
import lombok.RequiredArgsConstructor;

/** Feedback list for the staff (T25d). A USER gets 403. */
@RestController
@RequestMapping("/api/admin/feedback")
@PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
@RequiredArgsConstructor
public class AdminFeedbackController {

    private final FeedbackService service;

    @GetMapping
    public CursorPageDto<AdminFeedbackDto> list(@RequestParam(required = false) FeedbackStatus status,
                                                @RequestParam(required = false) String before,
                                                @RequestParam(required = false) Integer limit) {
        return service.list(status, before, limit);
    }

    @PostMapping("/{id}/seen")
    public ResponseEntity<Void> markSeen(@PathVariable UUID id) {
        service.markSeen(id);
        return ResponseEntity.noContent().build();
    }
}
