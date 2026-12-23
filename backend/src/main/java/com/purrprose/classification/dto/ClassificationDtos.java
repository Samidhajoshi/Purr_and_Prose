package com.purrprose.classification.dto;

import com.purrprose.book.dto.BookDtos.LevelInfo;
import com.purrprose.classification.BookLevelPrediction;
import com.purrprose.preference.ReadingLevel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ClassificationDtos {

    private ClassificationDtos() {
    }

    /** Body of POST /api/admin/books/{id}/classify. With a level: manual override. Without: run the classifier. */
    public record ClassifyRequest(ReadingLevel level) {
    }

    /**
     * One recorded decision. `applied` says whether it became the book's effective level (an automatic
     * prediction is not applied when a manual level exists). `effective` is the book's level afterwards.
     */
    public record PredictionDto(Long id, String level, BigDecimal confidence, String method, String modelVersion,
                                String textSource, Integer sampleWordCount, BigDecimal fleschReadingEase,
                                Map<String, Object> features, Long createdBy, Instant createdAt, boolean applied,
                                LevelInfo effective, List<String> notes) {

        public static PredictionDto from(BookLevelPrediction p, boolean applied, LevelInfo effective) {
            return from(p, applied, effective, List.of());
        }

        public static PredictionDto from(BookLevelPrediction p, boolean applied, LevelInfo effective, List<String> notes) {
            return new PredictionDto(p.getId(), p.getPredictedLevel().name(), p.getConfidence(), p.getMethod().name(),
                    p.getModelVersion(), p.getTextSource(), p.getSampleWordCount(), p.getFleschReadingEase(),
                    p.getFeatures(), p.getCreatedBy(), p.getCreatedAt(), applied, effective,
                    notes == null ? List.of() : notes);
        }
    }

    public record ClassifyAllResult(int classified, int noUsableText, int keptManualLevel, int failed) {
    }
}
