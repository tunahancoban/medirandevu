package com.medirandevu.common.web;

import java.util.Locale;

/** Prepares a free-text search for the repositories' LIKE queries. */
public final class SearchTerms {

    private SearchTerms() {}

    /**
     * Trimmed, every Turkish i (I, İ, ı) folded to "i" (the queries do the same to the names, so
     * "YILMAZ" finds "Yılmaz"), lower-case, and LIKE wildcards escaped so % and _ typed by the user
     * are searched literally. Returns "" for no search.
     */
    public static String normalize(String query) {
        if (query == null || query.isBlank()) {
            return "";
        }
        String folded = query.trim().replace('I', 'i').replace('İ', 'i').replace('ı', 'i')
                .toLowerCase(Locale.ROOT);
        return folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
