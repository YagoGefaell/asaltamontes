package io.github.yagogefaell.asaltamontes.common.exceptions;

import io.github.yagogefaell.asaltamontes.common.i18n.MessageKey;

/**
 * The invitation code does not work (400, {@code code=INVITE_INVALID}). One message for every cause (unknown, expired,
 * used up, revoked, missing) so the answer is no oracle for guessing codes.
 */
public class InvalidInviteException extends BadRequestException {
    public InvalidInviteException() {
        super(MessageKey.of("auth.invite.invalid"));
    }
}
