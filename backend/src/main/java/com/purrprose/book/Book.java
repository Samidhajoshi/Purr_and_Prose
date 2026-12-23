package com.purrprose.book;

import com.purrprose.preference.ReadingLevel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A catalogue book. Rows are created by the ingestion job; the API treats the catalogue as read-only,
 * except for reading-level classification (phase 3).
 */
@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 500)
    private String title;

    @Column(length = 500)
    private String subtitle;

    @Column(name = "normalized_title", nullable = false, length = 500)
    private String normalizedTitle;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "description_source", length = 20)
    private String descriptionSource;

    @Column(length = 10, unique = true)
    private String isbn10;

    @Column(length = 13, unique = true)
    private String isbn13;

    @Column(name = "publication_year")
    private Integer publicationYear;

    private String publisher;

    @Column(name = "page_count")
    private Integer pageCount;

    @Column(name = "language_code", length = 10)
    private String languageCode;

    @Column(name = "cover_url", length = 1000)
    private String coverUrl;

    @Column(name = "average_rating", precision = 3, scale = 2)
    private BigDecimal averageRating;

    @Column(name = "ratings_count", nullable = false)
    private int ratingsCount;

    @Column(name = "popularity_score", nullable = false)
    private double popularityScore;

    @Column(name = "open_library_work_id", length = 40, unique = true)
    private String openLibraryWorkId;

    @Column(name = "google_books_id", length = 40, unique = true)
    private String googleBooksId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reading_level", length = 20)
    private ReadingLevel readingLevel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reading_level_source", length = 20)
    private LevelSource readingLevelSource;

    @Column(name = "reading_level_confidence", precision = 4, scale = 3)
    private BigDecimal readingLevelConfidence;

    @ManyToMany
    @JoinTable(name = "book_authors",
            joinColumns = @JoinColumn(name = "book_id"),
            inverseJoinColumns = @JoinColumn(name = "author_id"))
    @OrderColumn(name = "author_order")
    @BatchSize(size = 50)
    private List<Author> authors = new ArrayList<>();

    @ManyToMany
    @JoinTable(name = "book_genres",
            joinColumns = @JoinColumn(name = "book_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id"))
    @BatchSize(size = 50)
    private Set<Genre> genres = new LinkedHashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Book() {
    }

    /** Used by tests and future admin tooling; ingestion writes rows directly. */
    public Book(String title) {
        setTitle(title);
    }

    public void setTitle(String title) {
        this.title = title;
        this.normalizedTitle = TextNormalizer.title(title);
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getSubtitle() { return subtitle; }
    public String getNormalizedTitle() { return normalizedTitle; }
    public String getDescription() { return description; }
    public String getDescriptionSource() { return descriptionSource; }
    public String getIsbn10() { return isbn10; }
    public String getIsbn13() { return isbn13; }
    public Integer getPublicationYear() { return publicationYear; }
    public String getPublisher() { return publisher; }
    public Integer getPageCount() { return pageCount; }
    public String getLanguageCode() { return languageCode; }
    public String getCoverUrl() { return coverUrl; }
    public BigDecimal getAverageRating() { return averageRating; }
    public int getRatingsCount() { return ratingsCount; }
    public double getPopularityScore() { return popularityScore; }
    public String getOpenLibraryWorkId() { return openLibraryWorkId; }
    public ReadingLevel getReadingLevel() { return readingLevel; }
    public LevelSource getReadingLevelSource() { return readingLevelSource; }
    public BigDecimal getReadingLevelConfidence() { return readingLevelConfidence; }
    public List<Author> getAuthors() { return authors; }
    public Set<Genre> getGenres() { return genres; }

    public Book withDescription(String d) { this.description = d; return this; }
    public Book withIsbn(String isbn10, String isbn13) { this.isbn10 = isbn10; this.isbn13 = isbn13; return this; }
    public Book withYear(Integer y) { this.publicationYear = y; return this; }
    public Book withPages(Integer p) { this.pageCount = p; return this; }
    public Book withRating(BigDecimal r, int count) { this.averageRating = r; this.ratingsCount = count; return this; }
    public Book withPopularity(double p) { this.popularityScore = p; return this; }
    public Book withLevel(ReadingLevel level, LevelSource source, BigDecimal confidence) {
        this.readingLevel = level;
        this.readingLevelSource = source;
        this.readingLevelConfidence = confidence;
        return this;
    }
}
