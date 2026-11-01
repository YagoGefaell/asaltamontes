package io.github.yagogefaell.asaltamontes.community.domain;

/** State of a request for the "Verificada" seal (T33). CANCELLED = closed by the system (owner or name changed). */
public enum VerificationStatus {
    PENDING, APPROVED, REJECTED, CANCELLED
}
