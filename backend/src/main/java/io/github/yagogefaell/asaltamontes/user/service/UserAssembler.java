package io.github.yagogefaell.asaltamontes.user.service;

import org.springframework.stereotype.Component;

import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.dto.HomeZoneDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserSelfDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserProfileDto;

@Component
public class UserAssembler {
    public UserSelfDto toUserMe(UserAccount user, UserProfile profile, long attendedCount) {
        return new UserSelfDto(
                user.getUsername(),
                user.getEmail(),
                user.getAccountType().name(),
                user.getRole().name(),
                user.getIsVerified(),
                user.getVerifiedAt() != null,
                user.getPassword() != null,
                safe(profile.getFullName()),
                safe(profile.getBio()),
                safe(profile.getCity()),
                safe(profile.getProfilePictureUrl()),
                profile.getBirthDate(),
                profile.getPhoneNumber(),
                profile.getIsPublicProfile(),
                profile.getDmPolicy().name(),
                profile.getFollowersCount(),
                profile.getFollowingCount(),
                attendedCount,
                profile.getHomeLat() == null ? null
                        : new HomeZoneDto(profile.getCity(), profile.getHomeLat(), profile.getHomeLng()),
                profile.getEventVisibility().name(),
                profile.getLocale()
        );
    }

    public UserProfileDto toUserProfile(UserAccount user, UserProfile profile, boolean isFollowing, boolean isFollowRequested,
                                        boolean canViewContent, boolean isBlockedByMe, long attendedCount,
                                        boolean canViewAttended) {
        return new UserProfileDto(
                user.getUsername(),
                user.getIsVerified(),
                user.getVerifiedAt() != null,
                safe(profile.getFullName()),
                safe(profile.getBio()),
                // T59a (Yago, 2026-12-01): her city is private, only used inside for suggestions; whoever wants to say
                // where she is from writes it in her bio. Always empty for other people
                "",
                safe(profile.getProfilePictureUrl()),
                profile.getIsPublicProfile(),
                isFollowing,
                isFollowRequested,
                canViewContent,
                isBlockedByMe,
                profile.getFollowersCount(),
                profile.getFollowingCount(),
                attendedCount,
                canViewAttended
        );
    }

    private String safe(String value) {
        return value != null ? value : "";
    }
}
