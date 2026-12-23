package io.github.yagogefaell.asaltamontes.auth.service;

import java.util.Locale;

import io.github.yagogefaell.asaltamontes.common.i18n.ServerMessages;
import io.github.yagogefaell.asaltamontes.infrastructure.mail.OutgoingEmail;
import io.github.yagogefaell.asaltamontes.user.domain.UserAccount;

/**
 * Texts of the account emails, {@code mail.*} in {@code messages*.properties}, in the language saved by the recipient
 * (T131c; without one, Spanish). The link is built by us from configuration and a base64url token: nothing from the user
 * goes in.
 */
final class AccountEmails {

    private AccountEmails() {
    }

    private static final String WRAP = "<div style=\"font-family:Arial,sans-serif;max-width:480px;margin:0 auto;color:#222\">";

    private static String button(String link, String label) {
        return "<p><a href=\"" + link + "\" style=\"display:inline-block;padding:12px 20px;background:#2d6a4f;color:#fff;"
                + "border-radius:8px;text-decoration:none\">" + label + "</a></p>";
    }

    /** Heading, paragraphs, an optional button and the small print, the layout of every account email. */
    private static String html(String heading, String button, String note, String... paragraphs) {
        StringBuilder html = new StringBuilder(WRAP).append("<h2>").append(heading).append("</h2>");
        for (String paragraph : paragraphs) {
            html.append("<p>").append(paragraph).append("</p>");
        }
        if (button != null) {
            html.append(button);
        }
        return html.append("<p style=\"font-size:13px;color:#666\">").append(note).append("</p></div>").toString();
    }

    /** The language she chose in Ajustes → Idioma (T131a); Spanish if she never did. */
    static Locale localeOf(UserAccount user) {
        return ServerMessages.locale(user.getProfile() == null ? null : user.getProfile().getLocale());
    }

    private static String t(Locale locale, String key, Object... args) {
        return ServerMessages.get(locale, key, args);
    }

    /** An email without a link: subject, plain text, heading, paragraphs and small print, all under {@code mail.<name>}. */
    private static OutgoingEmail plain(String to, Locale l, String name, Object... args) {
        String k = "mail." + name;
        return new OutgoingEmail(to, t(l, k + ".subject"), t(l, k + ".text", args),
                html(t(l, k + ".heading"), null, t(l, k + ".note"), t(l, k + ".intro", args)));
    }

    static OutgoingEmail verifyEmail(String to, String link, long hoursValid, Locale l) {
        String hours = String.valueOf(hoursValid);
        return new OutgoingEmail(to, t(l, "mail.verify.subject"), t(l, "mail.verify.text", link, hours),
                html(t(l, "mail.verify.heading"), button(link, t(l, "mail.verify.button")), t(l, "mail.verify.note", hours),
                        t(l, "mail.verify.intro")));
    }

    static OutgoingEmail resetPassword(String to, String link, long minutesValid, Locale l) {
        String minutes = String.valueOf(minutesValid);
        return new OutgoingEmail(to, t(l, "mail.reset.subject"), t(l, "mail.reset.text", link, minutes),
                html(t(l, "mail.reset.heading"), button(link, t(l, "mail.reset.button")), t(l, "mail.reset.note", minutes),
                        t(l, "mail.reset.intro")));
    }

    /** For an account that only has Google: there is no password to reset. */
    static OutgoingEmail resetPasswordGoogleOnly(String to, Locale l) {
        return plain(to, l, "resetGoogleOnly");
    }

    static OutgoingEmail passwordChanged(String to, Locale l) {
        return plain(to, l, "passwordChanged");
    }

    /** T24g: a Google-only account now has a password too. */
    static OutgoingEmail passwordCreated(String to, Locale l) {
        return plain(to, l, "passwordCreated");
    }

    /** BUG-083: a Google login claimed an unverified account that had a password. */
    static OutgoingEmail accountClaimedWithGoogle(String to, Locale l) {
        return plain(to, l, "claimedWithGoogle");
    }

    /** To the NEW address: the link that proves it is hers. */
    static OutgoingEmail confirmNewEmail(String to, String link, long hoursValid, Locale l) {
        String hours = String.valueOf(hoursValid);
        return new OutgoingEmail(to, t(l, "mail.confirmNewEmail.subject"), t(l, "mail.confirmNewEmail.text", link, hours),
                html(t(l, "mail.confirmNewEmail.heading"), button(link, t(l, "mail.confirmNewEmail.button")),
                        t(l, "mail.confirmNewEmail.note", hours), t(l, "mail.confirmNewEmail.intro")));
    }

    /** To the OLD address when a change is requested, so the owner can react. */
    static OutgoingEmail emailChangeRequested(String to, String maskedNewAddress, Locale l) {
        return new OutgoingEmail(to, t(l, "mail.emailChangeRequested.subject"),
                t(l, "mail.emailChangeRequested.text", maskedNewAddress),
                html(t(l, "mail.emailChangeRequested.heading"), null, t(l, "mail.emailChangeRequested.note"),
                        t(l, "mail.emailChangeRequested.intro", "<b>" + maskedNewAddress + "</b>")));
    }

    /** To the OLD address once the change is done. */
    static OutgoingEmail emailChanged(String to, String maskedNewAddress, Locale l) {
        return new OutgoingEmail(to, t(l, "mail.emailChanged.subject"), t(l, "mail.emailChanged.text", maskedNewAddress),
                html(t(l, "mail.emailChanged.heading"), null, t(l, "mail.emailChanged.note"),
                        t(l, "mail.emailChanged.intro", "<b>" + maskedNewAddress + "</b>")));
    }

    /** To her own address when she asks to delete the account: when it happens and how to cancel it. */
    static OutgoingEmail accountDeletionRequested(String to, String date, long graceDays, Locale l) {
        return new OutgoingEmail(to, t(l, "mail.deletionRequested.subject"),
                t(l, "mail.deletionRequested.text", date, String.valueOf(graceDays)),
                html(t(l, "mail.deletionRequested.heading", date), null, t(l, "mail.deletionRequested.note"),
                        t(l, "mail.deletionRequested.intro"), t(l, "mail.deletionRequested.keep")));
    }

    /** She logged in during the grace period: the deletion is cancelled. */
    static OutgoingEmail accountRecovered(String to, Locale l) {
        return plain(to, l, "recovered");
    }

    /** "ana@example.com" -> "a**@example.com": enough to recognise it, not enough to reveal it. */
    static String mask(String email) {
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        // The text goes into an HTML email and the address is whatever the requester typed: only harmless characters survive
        return (email.charAt(0) + "***" + email.substring(at)).replaceAll("[^A-Za-z0-9._@*+-]", "?");
    }
}
