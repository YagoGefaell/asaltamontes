package io.github.yagogefaell.asaltamontes.admin.staff;

import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Usernames nobody can take. Callers answer exactly like for any other taken username. Compared case-insensitively,
 * like every username.
 * <ul>
 *   <li>The username of the hidden STAFF account (BUG-133, D-041), from the configuration, not from the database: it
 *   must be taken even before the account exists (first deployment), and a person must never learn that it exists.</li>
 *   <li>The literal segments of {@code /api/users/**} (BUG-200): {@code /api/users/search}, {@code /following}... win
 *   over {@code /api/users/{username}}, so a profile with one of those names could never be reached.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ReservedUsernames {

    /** Literal first segments under /api/users. Keep in sync when a controller adds one. */
    static final Set<String> ROUTE_SEGMENTS = Set.of("me", "search", "follow", "following", "followers");

    private final StaffAdminProperties staffProperties;

    public boolean isReserved(String username) {
        if (username == null) {
            return false;
        }
        String candidate = username.trim();
        if (ROUTE_SEGMENTS.contains(candidate.toLowerCase(Locale.ROOT))) {
            return true;
        }
        String reserved = staffProperties.getAdminUsername();
        return reserved != null && !reserved.isBlank() && reserved.trim().equalsIgnoreCase(candidate);
    }
}
