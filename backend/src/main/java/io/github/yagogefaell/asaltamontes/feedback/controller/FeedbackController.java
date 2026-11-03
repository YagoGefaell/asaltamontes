package io.github.yagogefaell.asaltamontes.feedback.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.feedback.dto.CreateFeedbackDto;
import io.github.yagogefaell.asaltamontes.feedback.dto.FeedbackReceivedDto;
import io.github.yagogefaell.asaltamontes.feedback.service.FeedbackService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** "Enviar feedback" (T25d). Needs authentication like everything outside /auth. */
@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {

    private final FeedbackService service;

    @PostMapping
    public ResponseEntity<FeedbackReceivedDto> create(@AuthenticationPrincipal UserAccount currentUser,
                                                      @Valid @RequestBody CreateFeedbackDto dto,
                                                      @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(currentUser, dto, userAgent));
    }
}
