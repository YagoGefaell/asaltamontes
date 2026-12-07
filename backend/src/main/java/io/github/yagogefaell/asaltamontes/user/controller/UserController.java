package io.github.yagogefaell.asaltamontes.user.controller;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.dto.FirstStepsDto;
import io.github.yagogefaell.asaltamontes.user.dto.HomeZoneDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserUpdateDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserSelfDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserProfileDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;
import io.github.yagogefaell.asaltamontes.user.service.FirstStepsService;
import io.github.yagogefaell.asaltamontes.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RequestParam;


@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final FirstStepsService firstStepsService;

    @GetMapping("/me")
    public UserSelfDto getMe(@AuthenticationPrincipal UserAccount currentUser) {
        return userService.getMe(currentUser.getId());
    }

    @PatchMapping("/me")
    public UserSelfDto editMe(
            @AuthenticationPrincipal UserAccount currentUser,
            @Valid @RequestBody UserUpdateDto dto
    ) {
        return userService.editProfile(currentUser.getId(), dto);
    }

    /** Her zone for «Próximas cerca de ti» (T59a): a city and its centre, never her real position. */
    @PutMapping("/me/zone")
    public UserSelfDto setHomeZone(
            @AuthenticationPrincipal UserAccount currentUser,
            @Valid @RequestBody HomeZoneDto zone
    ) {
        return userService.setHomeZone(currentUser.getId(), zone);
    }

    @DeleteMapping("/me/zone")
    public ResponseEntity<Void> clearHomeZone(@AuthenticationPrincipal UserAccount currentUser) {
        userService.clearHomeZone(currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    /** «Primeros pasos» on Home (T86a, D-069): whether the card shows and which steps she has done. */
    @GetMapping("/me/first-steps")
    public ResponseEntity<FirstStepsDto> getFirstSteps(@AuthenticationPrincipal UserAccount currentUser) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(firstStepsService.get(currentUser.getId()));
    }

    /** She closed «Primeros pasos»: it does not come back on any device. */
    @DeleteMapping("/me/first-steps")
    public ResponseEntity<Void> dismissFirstSteps(@AuthenticationPrincipal UserAccount currentUser) {
        firstStepsService.dismiss(currentUser.getId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/search")
    public Page<UserSearchDto> getUsers(
            @AuthenticationPrincipal UserAccount currentUser,
            @RequestParam(required = false) String query,
            @PageableDefault(size = 20, sort = "username") Pageable pageable
    ) {
        if (query == null || query.isBlank()) {
            return userService.getAllUsers(currentUser.getId(), pageable);
        }

        return userService.searchUsersByUsername(query, currentUser.getId(), pageable);
    }

    @GetMapping("{username}")
    public UserProfileDto getUserByUsername(
        @AuthenticationPrincipal UserAccount currentUser,
        @PathVariable String username
    ) {
        return userService.getUserByUsername(username, currentUser.getId());
    }
}

