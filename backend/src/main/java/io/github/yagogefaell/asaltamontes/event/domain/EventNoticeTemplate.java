package io.github.yagogefaell.asaltamontes.event.domain;

/** T88: the quick notices the organizer sends to the people going («Avisar a las apuntadas»), with their fixed text. */
public enum EventNoticeTemplate {
    PLACE("Cambio de lugar"),
    RAIN("Aviso por lluvia"),
    DELAY("Vamos con retraso");

    private final String label;

    EventNoticeTemplate(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
