package com.purrprose.analytics.dto;

import java.util.List;

public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record ShelfCounts(int wantToRead, int currentlyReading, int read, int dropped, int total) {
    }

    /**
     * Progress towards the yearly goal. {@code expectedByNow} is the goal pro-rated to today's date;
     * {@code pace} is NO_GOAL, COMPLETE, AHEAD, ON_TRACK or BEHIND.
     */
    public record Goal(int year, Integer target, int readThisYear, double expectedByNow, String pace, String note) {
    }

    /** A reading milestone; {@code achieved} milestones are what the mascot celebrates. */
    public record Milestone(String code, String label, int threshold, boolean achieved) {
    }

    /**
     * Headline numbers. {@code pagesRead} sums page counts of READ books whose length is known
     * ({@code booksWithPages} of them). {@code undatedRead} counts READ books with no finish date
     * (typically added during onboarding), which yearly and monthly figures cannot include.
     */
    public record Overview(ShelfCounts shelves, Goal goal, long pagesRead, int booksWithPages,
                           Double averageRatingGiven, int ratedCount, int undatedRead,
                           List<Milestone> milestones) {
    }

    public record GenreCount(String name, String slug, int count, Double averageRating) {
    }

    public record AuthorCount(Long id, String name, int count) {
    }

    public record LevelCount(String level, int count) {
    }

    /** Taste profile from READ books only. A book with several genres counts once towards each. */
    public record Taste(int basedOnBooks, List<GenreCount> genres, List<AuthorCount> authors, List<LevelCount> levels) {
    }

    /** {@code month} is ISO year-month, e.g. 2026-03. */
    public record MonthActivity(String month, int finished, int started, long pages) {
    }

    public record Activity(List<MonthActivity> months, int undatedRead) {
    }
}
