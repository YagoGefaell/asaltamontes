package io.github.yagogefaell.asaltamontes.community.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.service.ZoneService;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import lombok.RequiredArgsConstructor;

/**
 * The communities of a place (D-081), shown while creating a community there. Under {@code /api/places} and not
 * {@code /api/communities/…}, where it would clash with the slug of a community.
 */
@RestController
@RequestMapping("/api/places")
@RequiredArgsConstructor
public class PlaceController {

    private final ZoneService service;

    /** In the zone of the town or within the configured distance of its centre, the verified ones first. At most 5. */
    @GetMapping("/communities")
    public List<CommunitySearchDto> communities(@RequestParam Double lat, @RequestParam Double lng,
                                                @AuthenticationPrincipal UserAccount currentUser) {
        return service.near(lat, lng, currentUser);
    }
}
