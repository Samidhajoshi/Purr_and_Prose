package com.purrprose.book.search;

import com.purrprose.preference.PreferredLength;
import com.purrprose.preference.ReadingLevel;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

/**
 * Query parameters for GET /api/books and /api/books/search. Every filter is optional and they combine with AND.
 *
 * @param q          free text: title words, author name or ISBN
 * @param searchIn   restrict q to one field
 * @param genre      genre slugs (any of)
 * @param readStatus filter by the caller's own library
 */
public record BookSearchCriteria(
        @Size(max = 200) String q,
        SearchField searchIn,
        @Size(max = 14) List<String> genre,
        Long authorId,
        ReadingLevel level,
        @Min(0) @Max(2100) Integer yearFrom,
        @Min(0) @Max(2100) Integer yearTo,
        @DecimalMin("0") @DecimalMax("5") BigDecimal minRating,
        PreferredLength length,
        ReadStatusFilter readStatus,
        SortOption sort,
        @Min(0) Integer page,
        @Min(1) @Max(50) Integer size) {

    public enum SearchField { ALL, TITLE, AUTHOR, ISBN }

    public enum ReadStatusFilter { ANY, READ, UNREAD }

    public enum SortOption { RELEVANCE, POPULARITY, RATING, NEWEST, TITLE }

    public BookSearchCriteria {
        q = q == null || q.isBlank() ? null : q.trim();
        searchIn = searchIn == null ? SearchField.ALL : searchIn;
        genre = genre == null ? List.of() : genre.stream().filter(g -> g != null && !g.isBlank()).toList();
        readStatus = readStatus == null ? ReadStatusFilter.ANY : readStatus;
        // Relevance only means something with a query; otherwise fall back to popularity.
        if (sort == null || (sort == SortOption.RELEVANCE && q == null)) {
            sort = q == null ? SortOption.POPULARITY : SortOption.RELEVANCE;
        }
        page = page == null ? 0 : page;
        size = size == null ? 20 : size;
    }

    /** Page-count bands for the length filter (also used by preference matching). */
    public static int[] pageRange(PreferredLength length) {
        return switch (length) {
            case SHORT -> new int[]{1, 249};
            case MEDIUM -> new int[]{250, 450};
            case LONG -> new int[]{451, Integer.MAX_VALUE};
            case ANY -> null;
        };
    }
}
