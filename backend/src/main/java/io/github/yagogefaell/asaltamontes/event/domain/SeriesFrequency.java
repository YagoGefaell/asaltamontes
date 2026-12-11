package io.github.yagogefaell.asaltamontes.event.domain;

/** How often a series repeats (T80a, D-065): every week or every two weeks, on the same day and local time. */
public enum SeriesFrequency {
    WEEKLY(1),
    BIWEEKLY(2);

    private final int weeks;

    SeriesFrequency(int weeks) {
        this.weeks = weeks;
    }

    /** Weeks between two occurrences. */
    public int weeks() {
        return weeks;
    }
}
