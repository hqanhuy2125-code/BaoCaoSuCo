package com.example.baocaosuco.integration.ui;

import java.util.Locale;

/**
 * Friendly name for the screen when the stored name is empty or looks technical (an id, an
 * e-mail or a long code). Display only: the stored data is never changed. Pure Java.
 */
public final class DisplayNameUi {
    private DisplayNameUi() { }

    /**
     * @param name     the stored display name, may be null
     * @param email    the stored e-mail, may be null
     * @param fallback the word to use when nothing readable is left (for example "Cư dân")
     */
    public static String friendly(String name, String email, String fallback) {
        String trimmed = name == null ? "" : name.trim();
        if (!trimmed.isEmpty() && !technical(trimmed)) return trimmed;
        String fromMail = fromEmail(email);
        return fromMail.isEmpty() ? fallback : fromMail;
    }

    /** An e-mail, a long code with no spaces, or digits only. */
    static boolean technical(String value) {
        if (value.indexOf('@') >= 0) return true;
        if (value.matches("\\d+")) return true;
        return value.length() >= 20 && value.indexOf(' ') < 0 && value.matches("[A-Za-z0-9_\\-:.]+");
    }

    /** "nguyen.van-an@mail.com" becomes "Nguyen Van An"; empty when the part is not readable. */
    static String fromEmail(String email) {
        if (email == null) return "";
        int at = email.indexOf('@');
        String local = (at > 0 ? email.substring(0, at) : email).trim();
        String spaced = local.replaceAll("[._\\-+]+", " ").replaceAll("\\d+", " ").trim();
        if (spaced.length() < 2 || technical(local.replaceAll("[._\\-+\\d]", ""))) return "";
        StringBuilder out = new StringBuilder();
        for (String word : spaced.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (out.length() > 0) out.append(' ');
            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return out.toString();
    }
}
