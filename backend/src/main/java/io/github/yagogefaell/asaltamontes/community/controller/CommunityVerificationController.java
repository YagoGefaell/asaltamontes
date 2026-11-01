package io.github.yagogefaell.asaltamontes.community.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.VerificationRequestDto;
import io.github.yagogefaell.asaltamontes.community.dto.VerificationRequestInputDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityVerificationService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The owner asks for the "Verificada" seal of her community and sees how her request stands (T33). */
@RestController
@RequestMapping("/api/communities/{slug}/verification-request")
@RequiredArgsConstructor
public class CommunityVerificationController {

    private final CommunityVerificationService service;

    @PostMapping
    public ResponseEntity<VerificationRequestDto> request(@PathVariable String slug,
                                                          @AuthenticationPrincipal UserAccount currentUser,
                                                          @Valid @RequestBody VerificationRequestInputDto body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.request(slug, body, currentUser));
    }

    @GetMapping
    public ResponseEntity<VerificationRequestDto> mine(@PathVariable String slug,
                                                       @AuthenticationPrincipal UserAccount currentUser) {
        VerificationRequestDto last = service.mine(slug, currentUser);
        return last == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(last);
    }
}
