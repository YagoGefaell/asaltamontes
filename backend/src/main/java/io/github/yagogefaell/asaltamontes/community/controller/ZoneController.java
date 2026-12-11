package io.github.yagogefaell.asaltamontes.community.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneDto;
import io.github.yagogefaell.asaltamontes.community.dto.ZoneRequestInputDto;
import io.github.yagogefaell.asaltamontes.community.service.ZoneService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The zones a community may pick (T82), the communities already in one, and «Mi zona no está». */
@RestController
@RequestMapping("/api/zones")
@RequiredArgsConstructor
public class ZoneController {

    private final ZoneService service;

    @GetMapping
    public List<ZoneDto> active() {
        return service.active();
    }

    /** D-064.3: shown before creating a community in the zone, the verified ones first. */
    @GetMapping("/{slug}/communities")
    public List<CommunitySearchDto> communities(@PathVariable String slug, @AuthenticationPrincipal UserAccount currentUser) {
        return service.communitiesIn(slug, currentUser);
    }

    @PostMapping("/requests")
    public ResponseEntity<Void> request(@AuthenticationPrincipal UserAccount currentUser,
                                        @Valid @RequestBody ZoneRequestInputDto body) {
        service.request(body, currentUser);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}
