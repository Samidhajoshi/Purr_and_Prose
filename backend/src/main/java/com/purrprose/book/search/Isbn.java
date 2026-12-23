package com.purrprose.book.search;

import com.purrprose.book.TextNormalizer;

import java.util.LinkedHashSet;
import java.util.Set;

/** ISBN helpers: a search for either form of an ISBN finds the book. */
public final class Isbn {

    private Isbn() {
    }

    /** True if the text is shaped like an ISBN-10 or ISBN-13 (hyphens and spaces allowed). */
    public static boolean looksLikeIsbn(String q) {
        return q != null && q.matches("[0-9Xx\\-\\s]{10,17}") && TextNormalizer.isbnDigits(q) != null;
    }

    /** Both forms of the ISBN where a conversion exists, e.g. 054792822X -> {054792822X, 9780547928227}. */
    public static Set<String> variants(String q) {
        String d = TextNormalizer.isbnDigits(q);
        Set<String> out = new LinkedHashSet<>();
        if (d == null) {
            return out;
        }
        out.add(d);
        if (d.length() == 10) {
            out.add(to13(d));
        } else if (d.startsWith("978")) {
            out.add(to10(d));
        }
        return out;
    }

    static String to13(String isbn10) {
        String core = "978" + isbn10.substring(0, 9);
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            sum += (core.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
        }
        return core + ((10 - sum % 10) % 10);
    }

    static String to10(String isbn13) {
        String core = isbn13.substring(3, 12);
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += (10 - i) * (core.charAt(i) - '0');
        }
        int check = (11 - sum % 11) % 11;
        return core + (check == 10 ? "X" : String.valueOf(check));
    }
}
