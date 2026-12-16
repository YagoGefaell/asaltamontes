package io.github.yagogefaell.asaltamontes.user.repository;

/** What the «Primeros pasos» card needs to know about her (T86a), read in one query. */
public interface FirstStepsRow {
    boolean getDismissed();
    boolean getPhoto();
    boolean getBio();
    boolean getZone();
    boolean getCommunity();
    boolean getEvent();
    /** Her account was created after the {@code since} the query was given. */
    boolean getRecent();
}
