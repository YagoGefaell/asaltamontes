package io.github.yagogefaell.asaltamontes.admin.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ConflictException;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import io.github.yagogefaell.asaltamontes.user.repository.UserAccountRepository;
import lombok.RequiredArgsConstructor;

/**
 * The ✓ of a verified account (T77, D-070, D-077): the same seal as a verified community, for the account of the
 * association. Only an ADMIN gives or takes it, from the panel, and every change goes to the audit log in the same
 * transaction. Nothing in the app lets an account set it on itself: the entity maps the column read-only.
 */
@Service
@RequiredArgsConstructor
public class AdminUserVerificationService {

    private final UserAccountRepository userRepository;
    private final AdminAuditLogRepository auditLog;

    @Transactional
    public void verify(UserAccount actor, String username) {
        UserAccount target = target(actor, username);
        if (target.getDeletionRequestedAt() != null) {
            throw new ConflictException("Esta cuenta está pendiente de borrado");
        }
        if (userRepository.markVerified(target.getId()) != 1) {
            throw new ConflictException("Esta cuenta ya está verificada");
        }
        audit(actor, AdminAction.USER_VERIFIED, target);
    }

    @Transactional
    public void unverify(UserAccount actor, String username) {
        UserAccount target = target(actor, username);
        if (userRepository.clearVerified(target.getId()) != 1) {
            throw new ConflictException("Esta cuenta no está verificada");
        }
        audit(actor, AdminAction.USER_UNVERIFIED, target);
    }

    /** ADMIN only (also checked by the controller); the hidden STAFF account and purged ones are not there. */
    private UserAccount target(UserAccount actor, String username) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException("No tienes permiso para esto");
        }
        return userRepository.findByUsernameIgnoreCase(username)
                .filter(user -> !user.isStaff() && user.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("Usuaria no encontrada"));
    }

    private void audit(UserAccount actor, AdminAction action, UserAccount target) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(action);
        entry.setTargetUserId(target.getId());
        auditLog.save(entry);
    }
}
