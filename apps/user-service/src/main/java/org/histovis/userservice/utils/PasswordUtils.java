package org.histovis.userservice.utils;

public final class PasswordUtils {

    private PasswordUtils() {
    }

    /**
     * Default password rule: local-part (username) of the email + "54321".
     * Example: "juan.perez@ucr.ac.cr" -> "juan.perez54321"
     */
    public static String defaultPasswordForEmail(String email) {
        if (email == null) {
            return "54321";
        }
        String trimmed = email.trim();
        int atIndex = trimmed.indexOf('@');
        String localPart = atIndex > 0 ? trimmed.substring(0, atIndex) : trimmed;
        return localPart + "54321";
    }
}
