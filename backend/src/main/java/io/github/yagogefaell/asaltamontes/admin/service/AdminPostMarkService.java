package io.github.yagogefaell.asaltamontes.admin.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.github.yagogefaell.asaltamontes.admin.domain.AdminAction;
import io.github.yagogefaell.asaltamontes.admin.domain.AdminAuditLog;
import io.github.yagogefaell.asaltamontes.admin.repository.AdminAuditLogRepository;
import io.github.yagogefaell.asaltamontes.common.exceptions.ForbiddenException;
import io.github.yagogefaell.asaltamontes.common.exceptions.NotFoundException;
import io.github.yagogefaell.asaltamontes.post.repository.PostRepository;
import io.github.yagogefaell.asaltamontes.report.domain.ReportTargetType;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccountRole;
import lombok.RequiredArgsConstructor;

/**
 * V-6 (T69c, D-052.13): the hand mark «Duplica una quedada» on a post (an event told as a post instead of published as
 * an event). Only an ADMIN puts it or takes it away; each change goes to the audit log in the same transaction and the
 * panel counts the marked posts per week ({@link AdminMetricsService}). Repeating a call changes nothing.
 */
@Service
@RequiredArgsConstructor
public class AdminPostMarkService {

    private final PostRepository postRepository;
    private final AdminAuditLogRepository auditLog;
    private final AdminMetricsService metrics;

    @Transactional
    public void markDuplicatesEvent(UserAccount actor, UUID postId) {
        Long id = post(actor, postId);
        if (postRepository.markDuplicatesEvent(id) == 1) {
            audit(actor, AdminAction.POST_DUPLICATE_MARKED, postId);
        }
    }

    @Transactional
    public void clearDuplicatesEvent(UserAccount actor, UUID postId) {
        Long id = post(actor, postId);
        if (postRepository.clearDuplicatesEvent(id) == 1) {
            audit(actor, AdminAction.POST_DUPLICATE_UNMARKED, postId);
        }
    }

    /** ADMIN only (also checked by the controller); a deleted or missing post is a 404. */
    private Long post(UserAccount actor, UUID postId) {
        if (actor == null || actor.getRole() != UserAccountRole.ADMIN) {
            throw new ForbiddenException("No tienes permiso para esto");
        }
        return postRepository.findLiveIdByPublicId(postId)
                .orElseThrow(() -> new NotFoundException("Publicación no encontrada"));
    }

    private void audit(UserAccount actor, AdminAction action, UUID postId) {
        AdminAuditLog entry = new AdminAuditLog();
        entry.setActorId(actor.getId());
        entry.setAction(action);
        entry.setTargetType(ReportTargetType.POST);
        entry.setTargetPublicId(postId);
        auditLog.save(entry);
        metrics.invalidate();
    }
}
