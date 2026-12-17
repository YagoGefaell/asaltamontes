package io.github.yagogefaell.asaltamontes.community.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.CommunityFiguresDto;
import io.github.yagogefaell.asaltamontes.community.service.CommunityFiguresService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/** «Cifras de la comunidad» (T69c-2): weekly counts of a verified community, only for its captains. */
@RestController
@RequiredArgsConstructor
public class CommunityFiguresController {

    private final CommunityFiguresService service;

    @GetMapping("/api/communities/{slug}/figures")
    public ResponseEntity<CommunityFiguresDto> figures(@PathVariable String slug,
                                                       @AuthenticationPrincipal UserAccount currentUser) {
        return ResponseEntity.ok(service.figures(slug, currentUser));
    }
}
