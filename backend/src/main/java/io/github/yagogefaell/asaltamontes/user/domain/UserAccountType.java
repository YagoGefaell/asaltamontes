package io.github.yagogefaell.asaltamontes.user.domain;

/**
 * Kind of account (T45a, D-041). {@code PERSON} is every normal account; {@code STAFF} is the hidden technical account
 * of the deployment: it only serves the administration panel and is invisible to the users.
 */
public enum UserAccountType {
    PERSON,
    STAFF
}
