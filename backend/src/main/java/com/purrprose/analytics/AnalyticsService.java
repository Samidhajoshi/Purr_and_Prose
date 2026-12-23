package com.purrprose.analytics;

import com.purrprose.analytics.dto.AnalyticsDtos.Activity;
import com.purrprose.analytics.dto.AnalyticsDtos.AuthorCount;
import com.purrprose.analytics.dto.AnalyticsDtos.GenreCount;
import com.purrprose.analytics.dto.AnalyticsDtos.Goal;
import com.purrprose.analytics.dto.AnalyticsDtos.LevelCount;
import com.purrprose.analytics.dto.AnalyticsDtos.Milestone;
import com.purrprose.analytics.dto.AnalyticsDtos.MonthActivity;
import com.purrprose.analytics.dto.AnalyticsDtos.Overview;
import com.purrprose.analytics.dto.AnalyticsDtos.ShelfCounts;
import com.purrprose.analytics.dto.AnalyticsDtos.Taste;
import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.library.ReadingStatus;
import com.purrprose.library.UserBook;
import com.purrprose.library.UserBookRepository;
import com.purrprose.preference.ReadingLevel;
import com.purrprose.preference.UserPreferences;
import com.purrprose.preference.UserPreferencesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Reading statistics, computed from the user's own library entries on every request (a personal library is
 * small, so there is nothing to cache or keep in sync). Nothing here is estimated or filled in: books without a
 * finish date are counted separately rather than assigned to a month.
 */
@Service
public class AnalyticsService {

    static final int[] READ_MILESTONES = {1, 5, 10, 25, 50, 100};
    static final int TOP_GENRES = 10;
    static final int TOP_AUTHORS = 8;

    private final UserBookRepository userBooks;
    private final UserPreferencesRepository preferences;
    private final Clock clock;

    public AnalyticsService(UserBookRepository userBooks, UserPreferencesRepository preferences, Clock clock) {
        this.userBooks = userBooks;
        this.preferences = preferences;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Overview overview(Long userId) {
        List<UserBook> library = userBooks.findAllByUserId(userId);
        LocalDate today = LocalDate.now(clock);
        List<UserBook> read = withStatus(library, ReadingStatus.READ);

        ShelfCounts shelves = new ShelfCounts(
                withStatus(library, ReadingStatus.WANT_TO_READ).size(),
                withStatus(library, ReadingStatus.CURRENTLY_READING).size(),
                read.size(),
                withStatus(library, ReadingStatus.DROPPED).size(),
                library.size());

        int readThisYear = (int) read.stream()
                .filter(ub -> ub.getFinishedAt() != null && ub.getFinishedAt().getYear() == today.getYear())
                .count();
        UserPreferences prefs = preferences.findByUserId(userId).orElse(null);
        Goal goal = goal(today, prefs == null ? null : prefs.getYearlyGoalBooks(),
                prefs == null ? null : prefs.getReadingGoalNote(), readThisYear);

        List<Integer> pages = read.stream().map(ub -> ub.getBook().getPageCount()).filter(Objects::nonNull).toList();
        List<Integer> ratings = read.stream().map(UserBook::getRating).filter(Objects::nonNull).toList();
        Double avgRating = ratings.isEmpty() ? null
                : Math.round(ratings.stream().mapToInt(Integer::intValue).average().orElse(0) * 100) / 100.0;

        List<Milestone> milestones = new ArrayList<>();
        for (int n : READ_MILESTONES) {
            milestones.add(new Milestone("READ_" + n, n == 1 ? "First book finished" : n + " books finished",
                    n, read.size() >= n));
        }
        if (goal.target() != null) {
            milestones.add(new Milestone("GOAL_" + goal.year(), "Reached your " + goal.year() + " goal",
                    goal.target(), "COMPLETE".equals(goal.pace())));
        }

        return new Overview(shelves, goal,
                pages.stream().mapToLong(Integer::longValue).sum(), pages.size(),
                avgRating, ratings.size(),
                (int) read.stream().filter(ub -> ub.getFinishedAt() == null).count(),
                milestones);
    }

    @Transactional(readOnly = true)
    public Taste taste(Long userId) {
        List<UserBook> read = withStatus(userBooks.findAllByUserId(userId), ReadingStatus.READ);

        record Tally(Genre genre, int count, int ratingSum, int rated) {
            Tally add(Integer rating) {
                return new Tally(genre, count + 1, ratingSum + (rating == null ? 0 : rating), rated + (rating == null ? 0 : 1));
            }
        }
        Map<Long, Tally> genres = new LinkedHashMap<>();
        Map<Long, AuthorCount> authors = new LinkedHashMap<>();
        Map<ReadingLevel, Integer> levels = new EnumMap<>(ReadingLevel.class);
        int unclassified = 0;

        for (UserBook ub : read) {
            Book b = ub.getBook();
            for (Genre g : b.getGenres()) {
                genres.merge(g.getId(), new Tally(g, 0, 0, 0).add(ub.getRating()), (old, x) -> old.add(ub.getRating()));
            }
            for (Author a : b.getAuthors()) {
                authors.merge(a.getId(), new AuthorCount(a.getId(), a.getName(), 1),
                        (old, x) -> new AuthorCount(old.id(), old.name(), old.count() + 1));
            }
            if (b.getReadingLevel() == null) {
                unclassified++;
            } else {
                levels.merge(b.getReadingLevel(), 1, Integer::sum);
            }
        }

        List<GenreCount> genreCounts = genres.values().stream()
                .sorted(Comparator.comparingInt(Tally::count).reversed().thenComparing(t -> t.genre().getName()))
                .limit(TOP_GENRES)
                .map(t -> new GenreCount(t.genre().getName(), t.genre().getSlug(), t.count(),
                        t.rated() == 0 ? null : Math.round(100.0 * t.ratingSum() / t.rated()) / 100.0))
                .toList();
        List<AuthorCount> authorCounts = authors.values().stream()
                .sorted(Comparator.comparingInt(AuthorCount::count).reversed().thenComparing(AuthorCount::name))
                .limit(TOP_AUTHORS)
                .toList();
        List<LevelCount> levelCounts = new ArrayList<>();
        for (ReadingLevel level : ReadingLevel.values()) {
            levelCounts.add(new LevelCount(level.name(), levels.getOrDefault(level, 0)));
        }
        levelCounts.add(new LevelCount("UNCLASSIFIED", unclassified));

        return new Taste(read.size(), genreCounts, authorCounts, levelCounts);
    }

    /** Books finished and started per calendar month, for the last {@code months} months including this one. */
    @Transactional(readOnly = true)
    public Activity activity(Long userId, int months) {
        List<UserBook> library = userBooks.findAllByUserId(userId);
        YearMonth end = YearMonth.now(clock);
        YearMonth start = end.minusMonths(months - 1L);

        Map<YearMonth, int[]> counts = new LinkedHashMap<>();
        Map<YearMonth, Long> pages = new LinkedHashMap<>();
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            counts.put(m, new int[2]);
            pages.put(m, 0L);
        }
        int undated = 0;
        for (UserBook ub : library) {
            if (ub.getStatus() == ReadingStatus.READ) {
                if (ub.getFinishedAt() == null) {
                    undated++;
                } else {
                    YearMonth m = YearMonth.from(ub.getFinishedAt());
                    if (counts.containsKey(m)) {
                        counts.get(m)[0]++;
                        Integer p = ub.getBook().getPageCount();
                        pages.merge(m, p == null ? 0L : p.longValue(), Long::sum);
                    }
                }
            }
            if (ub.getStartedAt() != null) {
                int[] c = counts.get(YearMonth.from(ub.getStartedAt()));
                if (c != null) {
                    c[1]++;
                }
            }
        }
        List<MonthActivity> out = counts.entrySet().stream()
                .map(e -> new MonthActivity(e.getKey().toString(), e.getValue()[0], e.getValue()[1], pages.get(e.getKey())))
                .toList();
        return new Activity(out, undated);
    }

    // ------------------------------------------------------------------------------------------------ helpers

    static Goal goal(LocalDate today, Integer target, String note, int readThisYear) {
        if (target == null || target <= 0) {
            return new Goal(today.getYear(), null, readThisYear, 0, "NO_GOAL", note);
        }
        double expected = target * (double) today.getDayOfYear() / today.lengthOfYear();
        String pace;
        if (readThisYear >= target) {
            pace = "COMPLETE";
        } else if (readThisYear > Math.ceil(expected)) {
            pace = "AHEAD";
        } else if (readThisYear < Math.floor(expected)) {
            pace = "BEHIND";
        } else {
            pace = "ON_TRACK";
        }
        return new Goal(today.getYear(), target, readThisYear, Math.round(expected * 10) / 10.0, pace, note);
    }

    private static List<UserBook> withStatus(List<UserBook> library, ReadingStatus status) {
        return library.stream().filter(ub -> ub.getStatus() == status).toList();
    }
}
