package io.github.yagogefaell.asaltamontes.recommendation;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.community.dto.CommunitySearchDto;
import io.github.yagogefaell.asaltamontes.community.dto.CursorPageDto;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService service;

    /** Public communities she could join, best first (T32a). {@code role} is always null: none of them is hers. */
    @GetMapping("/communities")
    public ResponseEntity<CursorPageDto<CommunitySearchDto>> communities(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String cursor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.communities(currentUser, limit, cursor));
    }

    /** People she could follow, best first (T32b). {@code isFollowing} is always false: she follows none of them. */
    @GetMapping("/users")
    public ResponseEntity<CursorPageDto<UserSearchDto>> users(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) String cursor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.users(currentUser, limit, cursor));
    }
}
