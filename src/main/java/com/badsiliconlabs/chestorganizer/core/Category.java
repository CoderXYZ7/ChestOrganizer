package com.badsiliconlabs.chestorganizer.core;

import java.util.Locale;

/** Helpers for category paths such as {@code materials/ingots}. */
public final class Category {

    private Category() {
    }

    /** Lower-cases, trims, collapses slashes and strips characters that would make commands awkward. */
    public static String normalize(String raw) {
        if (raw == null)
            return "misc";
        String s = raw.trim().toLowerCase(Locale.ROOT).replace('\\', '/');
        StringBuilder out = new StringBuilder();
        boolean lastSlash = true;
        for (char c : s.toCharArray()) {
            if (c == '/') {
                if (!lastSlash)
                    out.append('/');
                lastSlash = true;
            } else if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '.' || c == ':') {
                out.append(c);
                lastSlash = false;
            } else if (Character.isWhitespace(c)) {
                out.append('_');
                lastSlash = false;
            }
        }
        while (!out.isEmpty() && out.charAt(out.length() - 1) == '/')
            out.setLength(out.length() - 1);
        return out.isEmpty() ? "misc" : out.toString();
    }
}
