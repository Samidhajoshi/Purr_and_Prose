package com.purrprose.book;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Normalisation shared with ingestion/common.py; keep the two in sync.
 * Used for de-duplication keys and accent/punctuation-insensitive search.
 */
public final class TextNormalizer {

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}\\s]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern ARTICLE = Pattern.compile("^(the|a|an)\\s+");
    private static final Pattern INITIALS = Pattern.compile("\\b(\\p{L}) (?=\\p{L}\\b)");

    private TextNormalizer() {
    }

    /** Lower-case, accents and punctuation removed, whitespace collapsed. */
    public static String basic(String s) {
        if (s == null) {
            return "";
        }
        String t = MARKS.matcher(Normalizer.normalize(s, Normalizer.Form.NFKD)).replaceAll("");
        t = t.toLowerCase(Locale.ROOT).replace("&", " and ");
        t = NON_WORD.matcher(t).replaceAll(" ");
        return SPACES.matcher(t).replaceAll(" ").trim();
    }

    /** 'The Hobbit: or, There and Back Again' -> 'hobbit or there and back again'. */
    public static String title(String s) {
        return ARTICLE.matcher(basic(s)).replaceFirst("");
    }

    /** 'J.R.R. Tolkien' and 'J. R. R. Tolkien' -> 'jrr tolkien'. */
    public static String author(String s) {
        String t = basic(s);
        while (true) {
            String collapsed = INITIALS.matcher(t).replaceAll("$1");
            if (collapsed.equals(t)) {
                return t;
            }
            t = collapsed;
        }
    }

    /** Digits (and a trailing X) only, or null if it cannot be an ISBN. */
    public static String isbnDigits(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("[^0-9Xx]", "").toUpperCase(Locale.ROOT);
        return (d.length() == 10 || d.length() == 13) ? d : null;
    }
}
