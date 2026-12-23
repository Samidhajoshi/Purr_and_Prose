package com.purrprose.library;

import com.purrprose.book.Book;
import com.purrprose.user.User;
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
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

/** A book on a user's shelf. One row per (user, book): enforced by a UNIQUE constraint. */
@Entity
@Table(name = "user_books", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "book_id"}))
public class UserBook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ReadingStatus status;

    private Integer rating;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "progress_percent", nullable = false)
    private int progressPercent;

    @Column(name = "started_at")
    private LocalDate startedAt;

    @Column(name = "finished_at")
    private LocalDate finishedAt;

    @Column(name = "from_onboarding", nullable = false)
    private boolean fromOnboarding;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserBook() {
    }

    public UserBook(User user, Book book, ReadingStatus status) {
        this.user = user;
        this.book = book;
        this.status = status;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public Book getBook() { return book; }
    public ReadingStatus getStatus() { return status; }
    public Integer getRating() { return rating; }
    public String getNotes() { return notes; }
    public int getProgressPercent() { return progressPercent; }
    public LocalDate getStartedAt() { return startedAt; }
    public LocalDate getFinishedAt() { return finishedAt; }
    public boolean isFromOnboarding() { return fromOnboarding; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    void setStatus(ReadingStatus status) { this.status = status; }
    void setRating(Integer rating) { this.rating = rating; }
    void setNotes(String notes) { this.notes = notes; }
    void setProgressPercent(int progressPercent) { this.progressPercent = progressPercent; }
    void setStartedAt(LocalDate startedAt) { this.startedAt = startedAt; }
    void setFinishedAt(LocalDate finishedAt) { this.finishedAt = finishedAt; }
    void setFromOnboarding(boolean fromOnboarding) { this.fromOnboarding = fromOnboarding; }
}
