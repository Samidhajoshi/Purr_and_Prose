package com.purrprose.discovery.dto;

import com.purrprose.book.dto.BookDtos.BookSummary;

import java.util.List;

public final class DiscoveryDtos {

    private DiscoveryDtos() {
    }

    /**
     * A home-page row. {@code source} says what the ranking is based on: COMMUNITY (recent activity by this app's
     * readers) or CATALOGUE (imported popularity and ratings). {@code note} explains an empty row, e.g.
     * NO_FAVOURITE_GENRES.
     */
    public record Shelf(String source, List<BookSummary> items, String note) {
    }
}
