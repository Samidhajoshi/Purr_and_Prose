package com.purrprose.recommendation.dto;

import com.purrprose.book.dto.BookDtos.BookSummary;

import java.util.List;
import java.util.Map;

public final class RecommendationDtos {

    private RecommendationDtos() {
    }

    /** One human-readable reason, derived from a signal that actually contributed to the score. */
    public record Reason(String signal, String text, Long evidenceBookId) {
    }

    /** A book card plus why it was chosen. `signals` are the normalised 0–1 values of each signal. */
    public record RecommendedBook(BookSummary book, double score, Map<String, Double> signals, List<Reason> reasons) {
    }

    public record RecommendationFeed(List<RecommendedBook> items, Map<String, Double> weights, boolean strictLevel) {
    }
}
