package io.github.yagogefaell.asaltamontes.message.dto;

/** Her pending message requests (T130a). Apart from the unread chats: it never adds to the badge of Messages. */
public record RequestCountDto(long count) {
}
