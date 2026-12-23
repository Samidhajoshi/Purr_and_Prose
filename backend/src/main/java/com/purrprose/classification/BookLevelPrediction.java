package com.purrprose.classification;

import com.purrprose.book.Book;
import com.purrprose.book.LevelSource;
import com.purrprose.preference.ReadingLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * Append-only history of reading-level decisions for a book (automatic predictions and manual overrides).
 * The book row caches the effective level; this table keeps the evidence and who decided.
 */
@Entity
@Table(name = "book_level_predictions")
public class BookLevelPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "predicted_level", nullable = false, length = 20)
    private ReadingLevel predictedLevel;

    @Column(nullable = false, precision = 4, scale = 3)
    private BigDecimal confidence;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private LevelSource method;

    @Column(name = "model_version", length = 40)
    private String modelVersion;

    @Column(name = "text_source", length = 30)
    private String textSource;

    @Column(name = "sample_word_count")
    private Integer sampleWordCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "features_json")
    private Map<String, Object> features;

    @Column(name = "flesch_reading_ease", precision = 6, scale = 2)
    private BigDecimal fleschReadingEase;

    @Column(name = "created_by")
    private Long createdBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected BookLevelPrediction() {
    }

    public static BookLevelPrediction automatic(Book book, ReadingLevel level, BigDecimal confidence, String modelVersion,
                                                String textSource, int words, Map<String, Object> features,
                                                BigDecimal flesch) {
        BookLevelPrediction p = new BookLevelPrediction();
        p.book = book;
        p.predictedLevel = level;
        p.confidence = confidence;
        p.method = LevelSource.AUTOMATIC;
        p.modelVersion = modelVersion;
        p.textSource = textSource;
        p.sampleWordCount = words;
        p.features = features;
        p.fleschReadingEase = flesch;
        return p;
    }

    public static BookLevelPrediction manual(Book book, ReadingLevel level, Long adminId) {
        BookLevelPrediction p = new BookLevelPrediction();
        p.book = book;
        p.predictedLevel = level;
        p.confidence = BigDecimal.ONE.setScale(3);
        p.method = LevelSource.MANUAL;
        p.createdBy = adminId;
        return p;
    }

    public Long getId() { return id; }
    public Book getBook() { return book; }
    public ReadingLevel getPredictedLevel() { return predictedLevel; }
    public BigDecimal getConfidence() { return confidence; }
    public LevelSource getMethod() { return method; }
    public String getModelVersion() { return modelVersion; }
    public String getTextSource() { return textSource; }
    public Integer getSampleWordCount() { return sampleWordCount; }
    public Map<String, Object> getFeatures() { return features; }
    public BigDecimal getFleschReadingEase() { return fleschReadingEase; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
