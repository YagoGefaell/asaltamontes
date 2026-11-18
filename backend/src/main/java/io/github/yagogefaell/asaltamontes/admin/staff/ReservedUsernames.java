package io.github.yagogefaell.asaltamontes.admin.staff;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * The username of the hidden STAFF account (BUG-133, D-041) is reserved from the configuration, not from the database:
 * it must be taken even before the account exists (first deployment), and a person must never learn that it exists.
 * Callers answer exactly like for any other taken username. Compared case-insensitively, like every username.
 */
@Component
@RequiredArgsConstructor
public class ReservedUsernames {

    private final StaffAdminProperties staffProperties;

    public boolean isReserved(String username) {
        String reserved = staffProperties.getAdminUsername();
        return username != null && reserved != null && !reserved.isBlank()
                && reserved.trim().equalsIgnoreCase(username.trim());
    }
}
