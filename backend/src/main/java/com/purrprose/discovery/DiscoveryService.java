package com.purrprose.discovery;

import com.purrprose.book.Book;
import com.purrprose.book.BookRepository;
import com.purrprose.book.Genre;
import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.discovery.dto.DiscoveryDtos.Shelf;
import com.purrprose.library.UserBookRepository;
import com.purrprose.preference.UserPreferences;
import com.purrprose.preference.UserPreferencesRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Non-personalised discovery shelves for the home page. Each one ranks on a single, stated signal, so the UI
 * can say truthfully what the row is. Books already on the user's shelves are always left out.
 *
 * <p>The personalised ranking lives in the ML service; these rows are deliberately simple complements to it.
 */
@Service
public class DiscoveryService {

    /** Activity window for "trending". */
    static final Duration TRENDING_WINDOW = Duration.ofDays(30);
    /** A book needs this many distinct readers in the window to count as trending. */
    static final long TRENDING_MIN_READERS = 2;
    /** Below this many trending books the row falls back to catalogue popularity, and says so. */
    static final int TRENDING_MIN_BOOKS = 4;

    /** Bayesian prior strength for hidden gems: a book's rating is shrunk towards the mean as if it had this many extra ratings. */
    static final double GEM_PRIOR_RATINGS = 20;
    static final int GEM_MIN_RATINGS = 10;
    /** Gems must sit in the bottom share of catalogue popularity. */
    static final double GEM_MAX_POPULARITY_QUANTILE = 0.40;
    /**
     * At most one gem per author. Late sequels look like gems by construction (only fans of book one rate
     * book five, and fewer people read it), so without this cap one prolific series fills the row.
     */
    static final int GEM_MAX_PER_AUTHOR = 1;

    public static final String SOURCE_COMMUNITY = "COMMUNITY";
    public static final String SOURCE_CATALOGUE = "CATALOGUE";

    private final BookRepository books;
    private final UserBookRepository userBooks;
    private final UserPreferencesRepository preferences;
    private final Clock clock;

    public DiscoveryService(BookRepository books, UserBookRepository userBooks,
                            UserPreferencesRepository preferences, Clock clock) {
        this.books = books;
        this.userBooks = userBooks;
        this.preferences = preferences;
        this.clock = clock;
    }

    /**
     * Books other Purr &amp; Prose readers shelved or updated in the last 30 days. With too little activity (a new
     * install) this falls back to catalogue popularity and reports {@code source = CATALOGUE}, so the UI never
     * calls a static list "trending".
     */
    @Transactional(readOnly = true)
    public Shelf trending(Long userId, int limit) {
        Set<Long> mine = new HashSet<>(userBooks.findBookIdsByUserId(userId));
        Instant since = clock.instant().minus(TRENDING_WINDOW);
        List<Long> active = userBooks.recentActivity(since, TRENDING_MIN_READERS).stream()
                .map(row -> (Long) row[0])
                .filter(id -> !mine.contains(id))
                .limit(limit)
                .toList();
        if (active.size() >= TRENDING_MIN_BOOKS) {
            return new Shelf(SOURCE_COMMUNITY, inOrder(active), null);
        }
        List<Book> popular = books.findPopular(exclusion(mine), PageRequest.of(0, limit));
        return new Shelf(SOURCE_CATALOGUE, summaries(popular), null);
    }

    /** The most popular books in the user's favourite genres. Empty, with a note, if none are set. */
    @Transactional(readOnly = true)
    public Shelf popularInFavouriteGenres(Long userId, int limit) {
        List<Long> genreIds = favouriteGenreIds(userId);
        if (genreIds.isEmpty()) {
            return new Shelf(SOURCE_CATALOGUE, List.of(), "NO_FAVOURITE_GENRES");
        }
        Set<Long> mine = new HashSet<>(userBooks.findBookIdsByUserId(userId));
        return new Shelf(SOURCE_CATALOGUE,
                summaries(books.findPopularInGenres(genreIds, exclusion(mine), PageRequest.of(0, limit))), null);
    }

    /**
     * Highly rated but little-known books. Rank = Bayesian average rating
     * {@code (v·R + m·C) / (v + m)} with v ratings, mean R, global mean C and prior m, so a 5.0 from three people
     * does not beat a 4.4 from three hundred. Only books in the bottom 40% of popularity qualify. Books in the
     * user's favourite genres come first, and each author appears at most once.
     */
    @Transactional(readOnly = true)
    public Shelf hiddenGems(Long userId, int limit) {
        List<Object[]> stats = books.ratingStats();
        if (stats.isEmpty()) {
            return new Shelf(SOURCE_CATALOGUE, List.of(), null);
        }
        double popularityCap = quantile(books.allPopularityScores(), GEM_MAX_POPULARITY_QUANTILE);
        double globalMean = stats.stream().mapToDouble(r -> ((BigDecimal) r[2]).doubleValue()).average().orElse(0);
        Set<Long> mine = new HashSet<>(userBooks.findBookIdsByUserId(userId));
        Set<Long> inFavouriteGenres = new HashSet<>();
        List<Long> genreIds = favouriteGenreIds(userId);
        if (!genreIds.isEmpty()) {
            inFavouriteGenres.addAll(books.findIdsInGenres(genreIds));
        }

        record Candidate(Long id, double bayes, boolean favourite) {
        }
        List<Long> ranked = stats.stream()
                .filter(r -> (int) r[3] >= GEM_MIN_RATINGS && (double) r[1] <= popularityCap && !mine.contains((Long) r[0]))
                .map(r -> {
                    double v = (int) r[3];
                    double mean = ((BigDecimal) r[2]).doubleValue();
                    double bayes = (v * mean + GEM_PRIOR_RATINGS * globalMean) / (v + GEM_PRIOR_RATINGS);
                    return new Candidate((Long) r[0], bayes, inFavouriteGenres.contains((Long) r[0]));
                })
                .filter(c -> c.bayes() > globalMean)
                .sorted(Comparator.comparing(Candidate::favourite).reversed()
                        .thenComparing(Comparator.comparingDouble(Candidate::bayes).reversed())
                        .thenComparing(Candidate::id))
                .map(Candidate::id)
                .toList();
        return new Shelf(SOURCE_CATALOGUE, summaries(capPerAuthor(ranked, limit)), null);
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private List<Long> favouriteGenreIds(Long userId) {
        return preferences.findByUserId(userId)
                .map(UserPreferences::getFavouriteGenres)
                .map(gs -> gs.stream().map(Genre::getId).sorted().toList())
                .orElse(List.of());
    }

    /** Walks the ranking in order, keeping a book only if none of its authors already has GEM_MAX_PER_AUTHOR picks. */
    private List<Book> capPerAuthor(List<Long> ranked, int limit) {
        List<Book> picked = new ArrayList<>();
        Map<Long, Integer> perAuthor = new java.util.HashMap<>();
        int batch = Math.max(limit * 4, 40);
        for (int from = 0; from < ranked.size() && picked.size() < limit; from += batch) {
            List<Long> ids = ranked.subList(from, Math.min(ranked.size(), from + batch));
            Map<Long, Book> byId = books.findByIdIn(ids).stream().collect(Collectors.toMap(Book::getId, Function.identity()));
            for (Long id : ids) {
                Book b = byId.get(id);
                if (b == null || b.getAuthors().stream().anyMatch(a -> perAuthor.getOrDefault(a.getId(), 0) >= GEM_MAX_PER_AUTHOR)) {
                    continue;
                }
                b.getAuthors().forEach(a -> perAuthor.merge(a.getId(), 1, Integer::sum));
                picked.add(b);
                if (picked.size() == limit) {
                    break;
                }
            }
        }
        return picked;
    }

    private List<BookSummary> inOrder(List<Long> ids) {
        Map<Long, Book> byId = books.findByIdIn(ids).stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        return summaries(ids.stream().filter(byId::containsKey).map(byId::get).toList());
    }

    private static List<BookSummary> summaries(List<Book> list) {
        // Shelved books are excluded upstream, so no card here carries shelf state.
        return list.stream().map(b -> BookSummary.from(b, null)).toList();
    }

    /** JPQL "not in ()" is invalid, so an empty exclusion becomes a sentinel id no book has. */
    private static List<Long> exclusion(Set<Long> ids) {
        return ids.isEmpty() ? List.of(-1L) : new ArrayList<>(ids);
    }

    /** Linear-interpolated quantile (same definition as NumPy's default). */
    static double quantile(List<Double> values, double q) {
        if (values.isEmpty()) {
            return 0;
        }
        double[] v = values.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(v);
        double pos = q * (v.length - 1);
        int lo = (int) Math.floor(pos);
        int hi = Math.min(lo + 1, v.length - 1);
        return v[lo] + (pos - lo) * (v[hi] - v[lo]);
    }
}
