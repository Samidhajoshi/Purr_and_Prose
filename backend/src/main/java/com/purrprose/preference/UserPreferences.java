package com.purrprose.preference;

import com.purrprose.book.Author;
import com.purrprose.book.Genre;
import com.purrprose.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/** One preference profile per user, created empty at registration and filled during onboarding. */
@Entity
@Table(name = "user_preferences")
public class UserPreferences {

    /** Same value as the user's id (shared primary key). */
    @Id
    @Column(name = "user_id")
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToMany
    @JoinTable(name = "user_preferred_genres",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id"))
    private Set<Genre> favouriteGenres = new LinkedHashSet<>();

    @ManyToMany
    @JoinTable(name = "user_preferred_authors",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "author_id"))
    private Set<Author> favouriteAuthors = new LinkedHashSet<>();

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reading_level", length = 20)
    private ReadingLevel readingLevel;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "preferred_length", nullable = false, length = 20)
    private PreferredLength preferredLength = PreferredLength.ANY;

    @Column(name = "yearly_goal_books")
    private Integer yearlyGoalBooks;

    @Column(name = "reading_goal_note", length = 500)
    private String readingGoalNote;

    @Column(name = "strict_level_filter", nullable = false)
    private boolean strictLevelFilter;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserPreferences() {
    }

    public UserPreferences(User user) {
        this.user = user;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public Set<Genre> getFavouriteGenres() {
        return favouriteGenres;
    }

    public Set<Author> getFavouriteAuthors() {
        return favouriteAuthors;
    }

    public ReadingLevel getReadingLevel() {
        return readingLevel;
    }

    public void setReadingLevel(ReadingLevel readingLevel) {
        this.readingLevel = readingLevel;
    }

    public PreferredLength getPreferredLength() {
        return preferredLength;
    }

    public void setPreferredLength(PreferredLength preferredLength) {
        this.preferredLength = preferredLength;
    }

    public Integer getYearlyGoalBooks() {
        return yearlyGoalBooks;
    }

    public void setYearlyGoalBooks(Integer yearlyGoalBooks) {
        this.yearlyGoalBooks = yearlyGoalBooks;
    }

    public String getReadingGoalNote() {
        return readingGoalNote;
    }

    public void setReadingGoalNote(String readingGoalNote) {
        this.readingGoalNote = readingGoalNote;
    }

    public boolean isStrictLevelFilter() {
        return strictLevelFilter;
    }

    public void setStrictLevelFilter(boolean strictLevelFilter) {
        this.strictLevelFilter = strictLevelFilter;
    }
}
