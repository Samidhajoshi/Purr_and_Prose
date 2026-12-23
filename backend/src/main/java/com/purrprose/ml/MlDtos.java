package com.purrprose.ml;

import java.util.List;
import java.util.Map;

/** Wire format of the Python ML service (JSON, camelCase). Kept separate from the public API DTOs. */
public final class MlDtos {

    private MlDtos() {
    }

    public record Interaction(Long bookId, String status, Integer rating) {
    }

    /** Everything the engine needs to know about a user; the ML service stores no user data. */
    public record UserContext(String readingLevel, List<String> favouriteGenres, List<String> favouriteAuthors,
                              String preferredLength, List<Interaction> interactions) {
    }

    public record RecommendRequest(UserContext user, int limit, boolean includeRead, boolean strictLevel,
                                   List<Long> excludeBookIds) {
    }

    public record ExplainRequest(UserContext user, Long bookId) {
    }

    public record SimilarRequest(Long bookId, int limit, List<Long> excludeBookIds) {
    }

    public record ClassifyRequest(Long bookId) {
    }

    public record Reason(String signal, String text, Long evidenceBookId) {
    }

    public record Recommendation(Long bookId, double score, Map<String, Double> signals, List<Reason> reasons) {
    }

    public record RecommendResponse(List<Recommendation> items, Map<String, Double> weights) {
    }

    public record Classification(Long bookId, String level, double confidence, String method, String modelVersion,
                                 String textSource, int sampleWordCount, double fleschReadingEase,
                                 Map<String, Object> features, List<String> notes) {
    }
}
