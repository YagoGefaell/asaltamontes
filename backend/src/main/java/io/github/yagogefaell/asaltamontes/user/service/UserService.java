package io.github.yagogefaell.asaltamontes.user.service;

import java.util.Map;
import java.util.UUID;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;
import io.github.yagogefaell.asaltamontes.common.pagination.SortWhitelist;
import io.github.yagogefaell.asaltamontes.event.domain.EventVisibility;
import io.github.yagogefaell.asaltamontes.media.domain.MediaPurpose;
import io.github.yagogefaell.asaltamontes.media.service.MediaCleanupService;
import io.github.yagogefaell.asaltamontes.media.service.MediaReferenceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.common.exceptions.UserNotFoundException;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.domain.UserProfile;
import io.github.yagogefaell.asaltamontes.user.dto.HomeZoneDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserUpdateDto;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import io.github.yagogefaell.asaltamontes.user.repository.FollowRequestRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserFollowRepository;
import io.github.yagogefaell.asaltamontes.user.repository.UserProfileRepository;
import io.github.yagogefaell.asaltamontes.user.dto.UserSelfDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserProfileDto;
import io.github.yagogefaell.asaltamontes.user.dto.UserSearchDto;
import io.github.yagogefaell.asaltamontes.legal.LegalService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;

@Service
@RequiredArgsConstructor
public class UserService implements UserDetailsService {

    // BUG-196: only public fields; ordering by email, password hash or phone would be an oracle for them
    private static final SortWhitelist USER_SEARCH_SORT = new SortWhitelist(Map.of("username", "u.username"), "username");

    private final UserAccountRepository userAccountRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserFollowRepository userFollowRepository;
    private final FollowRequestRepository followRequestRepository;
    private final FollowService followService;
    private final BlockService blockService;
    private final UserValidator validator;
    private final UserProfileUpdater updater;
    private final UserAssembler assembler;
    private final PasswordEncoder passwordEncoder;
    private final UsernameGenerator usernameGenerator;
    private final MediaReferenceService mediaReferences;
    private final MediaCleanupService mediaCleanup;
    private final LegalService legal;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Transactional
    public UserAccount registerUserWithProfile(
            String fullName,
            String username,
            String email,
            String password,
            String confirmPassword
    ) {
        return registerUserWithProfile(fullName, username, email, password, confirmPassword, null);
    }

    @Transactional
    public UserAccount registerUserWithProfile(
            String fullName,
            String username,
            String email,
            String password,
            String confirmPassword,
            String acceptedTermsVersion
    ) {
        legal.requireCurrent(acceptedTermsVersion);
        validator.validateNewUser(fullName, username, email, password, confirmPassword);

        UserAccount user = new UserAccount();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(UserAccountRole.USER);
        user.setIsVerified(false);
        legal.stamp(user, acceptedTermsVersion);

        user = userAccountRepository.save(user);

        UserProfile profile = new UserProfile();
        profile.setUser(user);
        profile.setFullName(fullName);
        profile.setIsPublicProfile(false);
        profile.setEventVisibility(EventVisibility.FOLLOWERS);

        userProfileRepository.save(profile);

        return user;
    }

    @Transactional(readOnly = true)
    public java.util.Optional<UserAccount> findByEmail(String email) {
        return userAccountRepository.findByEmailIgnoreCase(email);
    }

    /**
     * Waits for any other transaction creating an account with this email, then looks again. Two simultaneous
     * completions of one Google sign-up must not both redeem an invitation, and the second must not fail on the unique
     * email: after the lock she finds the account the first one created.
     */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public java.util.Optional<UserAccount> lockAndFindByEmail(String email) {
        userAccountRepository.lockEmailForCreation(email);
        return userAccountRepository.findByEmailIgnoreCase(email);
    }

    /** A free, valid username to suggest to someone signing up with Google (BUG-112); she may change it. */
    @Transactional(readOnly = true)
    public String suggestUsername(String name) {
        return usernameGenerator.generate(name);
    }

    /**
     * Creates the account of a Google sign-up (BUG-112), with what she chose in the form: verified email (Google proved
     * it, AuthService checked email_verified, BUG-024), no password, and the same terms and username rules as the normal
     * sign-up. The caller serialises per email and has checked that the email has no account.
     */
    @Transactional
    public UserAccount createGoogleUser(String email, String username, String fullName, String picture,
                                        String acceptedTermsVersion) {
        legal.requireCurrent(acceptedTermsVersion);
        validator.validateNewGoogleUser(fullName, username);

        UserAccount user = new UserAccount();
        user.setEmail(email);
        user.setUsername(username);
        user.setPasswordHash(null);
        user.setRole(UserAccountRole.USER);
        user.setIsVerified(true);
        legal.stamp(user, acceptedTermsVersion);

        user = userAccountRepository.save(user);

        UserProfile profile = new UserProfile();
        profile.setUser(user);
        profile.setFullName(fullName);
        profile.setProfilePictureUrl(picture);
        profile.setIsPublicProfile(false);
        profile.setEventVisibility(EventVisibility.FOLLOWERS);

        userProfileRepository.save(profile);

        return user;
    }

    @Transactional
    public UserSelfDto editProfile(long id, UserUpdateDto dto) {

        validator.validateProfileChange(id, dto);

        UserAccount user = userAccountRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        UserProfile profile = userProfileRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        boolean wasPublic = Boolean.TRUE.equals(profile.getIsPublicProfile());
        updater.applyChanges(user, profile, dto);
        if (wasPublic && !Boolean.TRUE.equals(profile.getIsPublicProfile()) && dto.eventVisibility() == null
                && profile.getEventVisibility() == EventVisibility.PUBLIC) {
            // T129: a private account defaults to her followers. Only the setting: the events she already created stay
            // as they are, so nobody who saw them or meant to join loses them without notice.
            profile.setEventVisibility(EventVisibility.FOLLOWERS);
        }
        changeEventVisibility(profile, dto.eventVisibility());
        linkAvatar(profile, dto);
        if (!wasPublic && Boolean.TRUE.equals(profile.getIsPublicProfile())) {
            // Private to public (T23a): nobody has to wait for approval any more. The reverse expels nobody.
            followService.approveAllPending(id);
        }

        return assembler.toUserMe(user, profile, userProfileRepository.countAttendedEvents(user.getId()));
    }

    /** T94 (D-075): her personal events are for everyone or for her friends; her future ones follow the change. */
    private void changeEventVisibility(UserProfile profile, EventVisibility visibility) {
        if (visibility == null || visibility == profile.getEventVisibility()) {
            return;
        }
        if (visibility != EventVisibility.PUBLIC && !visibility.isPersonal()) {
            throw new BadRequestException(MessageKey.of("user.eventVisibility.invalid"));
        }
        profile.setEventVisibility(visibility);
        eventPublisher.publishEvent(new PersonalEventVisibilityChanged(profile.getUserId(), visibility));
    }

    /**
     * Sets or removes the profile picture when the request carries one. The previous picture is deleted when
     * nothing else references it; an unchanged legacy external URL (e.g. the Google one) is kept as is.
     */
    private void linkAvatar(UserProfile profile, UserUpdateDto dto) {
        if (dto.avatarMediaId() == null && dto.profilePictureUrl() == null) {
            return;
        }
        UUID previous = profile.getAvatarMediaId();
        String legacyExternal = previous == null ? profile.getProfilePictureUrl() : null;
        MediaReferenceService.Linked avatar = mediaReferences.link(dto.avatarMediaId(), dto.profilePictureUrl(),
                MediaPurpose.AVATAR, profile.getUserId(), legacyExternal);
        profile.setAvatarMediaId(avatar.mediaId());
        profile.setProfilePictureUrl(avatar.url());
        if (previous != null && !previous.equals(avatar.mediaId())) {
            mediaCleanup.deleteIfUnreferenced(previous, null);
        }
    }

    /**
     * Sets her zone (T59a, D-052.12): the city of her profile and its centre (one value, Yago). The coordinates are rounded to 2 decimals (~1 km) here and
     * by the column itself, so a precise position sent by mistake (e.g. raw GPS) is never stored.
     */
    @Transactional
    public UserSelfDto setHomeZone(long id, HomeZoneDto zone) {
        UserAccount user = userAccountRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        UserProfile profile = userProfileRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        profile.setCity(zone.city());
        profile.setHomeLat(HomeZone.round(zone.latitude()));
        profile.setHomeLng(HomeZone.round(zone.longitude()));
        return assembler.toUserMe(user, profile, userProfileRepository.countAttendedEvents(user.getId()));
    }

    /** Forgets her zone, city included (T59a): «Próximas cerca de ti» falls back to the events of her communities. */
    @Transactional
    public void clearHomeZone(long id) {
        UserProfile profile = userProfileRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
        profile.setCity(null);
        profile.setHomeLat(null);
        profile.setHomeLng(null);
    }

    @Transactional(readOnly = true)
    public UserSelfDto getMe(long id) {
        UserAccount user = userAccountRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        UserProfile profile = userProfileRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));

        return assembler.toUserMe(user, profile, userProfileRepository.countAttendedEvents(user.getId()));
    }

    public Page<UserSearchDto> searchUsersByUsername(String query, Long excludeId, Pageable pageable) {
        if (query == null || query.isBlank()) {
            return Page.empty(pageable);
        }

        return userAccountRepository.searchUsersByUsername(escapeLike(query), excludeId, USER_SEARCH_SORT.apply(pageable));
    }

    /** Makes {@code \}, {@code %} and {@code _} literal in a LIKE pattern (the query declares ESCAPE '\'). */
    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public UserAccount loadUserById(long id) {
        return userAccountRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException(id));
    }

    /** The accounts whose lower-cased username is in the collection; the ones that do not exist are simply missing. */
    public java.util.List<UserAccount> loadUsersByUsernames(java.util.Collection<String> usernames) {
        return userAccountRepository.findByLowerUsernameIn(usernames);
    }

    public UserProfileDto getUserByUsername(String username, Long requesterId) {
        UserAccount user = userAccountRepository.findVisibleByUsernameIgnoreCase(username)
                .orElseThrow(() -> new UserNotFoundException(username));

        UserProfile profile = userProfileRepository.findById(user.getId())
                .orElseThrow(() -> new UserNotFoundException(username));

        // Whoever blocked the requester does not exist for her (404, like an unknown username)
        if (blockService.hasBlocked(user.getId(), requesterId)) {
            throw new UserNotFoundException(username);
        }

        boolean isFollowing = userFollowRepository.existsByFollowerIdAndFollowingId(requesterId, user.getId());
        boolean isFollowRequested = !isFollowing
                && followRequestRepository.existsByFollowerIdAndFollowedId(requesterId, user.getId());
        boolean canViewContent = requesterId.equals(user.getId())
                || Boolean.TRUE.equals(profile.getIsPublicProfile()) || isFollowing;
        boolean isBlockedByMe = blockService.hasBlocked(requesterId, user.getId());
        // D-072: which events she went to reveals where and when she runs, so only she and her friends (D-059) see it
        boolean canViewAttended = requesterId.equals(user.getId())
                || (isFollowing && userFollowRepository.existsByFollowerIdAndFollowingId(user.getId(), requesterId));

        return assembler.toUserProfile(user, profile, isFollowing, isFollowRequested, canViewContent, isBlockedByMe,
                userProfileRepository.countAttendedEvents(user.getId()), canViewAttended);
    }

    public Page<UserSearchDto> getAllUsers(Long userId, Pageable pageable) {
        return userAccountRepository.searchAllUsers(userId, USER_SEARCH_SORT.apply(pageable));
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        return userAccountRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException("User not found: " + username));
    }
}
