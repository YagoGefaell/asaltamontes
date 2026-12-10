package io.github.yagogefaell.asaltamontes.user.domain;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Getter
@Setter
@NoArgsConstructor
@Table(name="users")
public class UserAccount implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Column(nullable = true, length = 100)
    private String passwordHash;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private UserAccountRole role;

    /** {@code STAFF}: hidden administration account created by the deployment (T45a, D-041). Never changes after creation. */
    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 10, updatable = false)
    private UserAccountType accountType = UserAccountType.PERSON;

    @Column(name = "is_verified", nullable = false)
    private Boolean isVerified;

    /**
     * T77 (D-070, D-077): the ✓ of a verified account, set only from the administration panel. Read-only for the entity:
     * no save of an account (profile edit, sign-up, a stale copy) can set or clear it; only the bulk updates of
     * {@code UserAccountRepository#markVerified}/{@code #clearVerified} and the purge write the column.
     */
    @Column(name = "verified_at", insertable = false, updatable = false)
    private LocalDateTime verifiedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /** Temporary suspension (T23c2): she cannot log in, refresh or use the API until then. Ignored when {@link #suspendedPermanently}. */
    @Column(name = "suspended_until")
    private LocalDateTime suspendedUntil;

    @Column(name = "suspended_permanently", nullable = false)
    private boolean suspendedPermanently;

    /** She asked to delete her account (T24c): hidden and without sessions until the grace period ends; logging in again clears it. */
    @Column(name = "deletion_requested_at")
    private LocalDateTime deletionRequestedAt;

    /** The purge ran: the row is an anonymous tombstone that only keeps other people's content consistent. */
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    /** Version of the legal texts she accepted when she created the account (T25c); null for older accounts. */
    @Column(name = "terms_version", length = 32)
    private String termsVersion;

    @Column(name = "terms_accepted_at")
    private LocalDateTime termsAcceptedAt;

    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private UserProfile profile;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !isSuspended();
    }

    /** Suspended now: forever, or until a date that has not passed yet. A temporary suspension ends by itself. */
    public boolean isSuspended() {
        return suspendedPermanently || (suspendedUntil != null && suspendedUntil.isAfter(LocalDateTime.now()));
    }

    public boolean isStaff() {
        return accountType == UserAccountType.STAFF;
    }

    /** Waiting for the purge, or already purged: out of sessions and of every listing. */
    public boolean isDeactivated() {
        return deletionRequestedAt != null || deletedAt != null;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        // An unverified email does not stop her from logging in; what she can do is decided by VerifiedGuard (BUG-025)
        return true;
    }

    // Identity by primary key (Hibernate's recommended pattern): no lazy relations in equals/hashCode/toString,
    // stable across persist and valid for Hibernate proxies.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof UserAccount other)) return false;
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return UserAccount.class.hashCode();
    }

    @Override
    public String toString() {
        return "UserAccount{id=" + id + "}";
    }
}
