package io.github.yagogefaell.asaltamontes.common.exceptions;

/** A Google login for an email without account while registration is INVITE_ONLY and no code came (403, {@code code=INVITE_REQUIRED}). */
public class InviteRequiredException extends ForbiddenException {
    public InviteRequiredException() {
        super("Necesitas un código de invitación para crear tu cuenta");
    }
}
