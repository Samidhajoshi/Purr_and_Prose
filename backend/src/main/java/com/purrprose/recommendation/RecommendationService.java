package com.purrprose.recommendation;

import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.BookRepository;
import com.purrprose.book.Genre;
import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.book.dto.BookDtos.ShelfRef;
import com.purrprose.common.exception.ApiException;
import com.purrprose.library.LibraryService;
import com.purrprose.library.ReadingStatus;
import com.purrprose.library.UserBook;
import com.purrprose.library.UserBookRepository;
import com.purrprose.ml.MlClient;
import com.purrprose.ml.MlDtos;
import com.purrprose.ml.MlDtos.Interaction;
import com.purrprose.ml.MlDtos.UserContext;
import com.purrprose.preference.UserPreferences;
import com.purrprose.preference.UserPreferencesRepository;
import com.purrprose.recommendation.dto.RecommendationDtos.BecauseYouRead;
import com.purrprose.recommendation.dto.RecommendationDtos.Reason;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendationFeed;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendedBook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds the user's context from the database, asks the ML service to rank, and turns the ranked ids into
 * book cards. No scoring happens here — the engine is the single place recommendation logic lives.
 */
@Service
public class RecommendationService {

    private final MlClient ml;
    private final UserPreferencesRepository preferences;
    private final UserBookRepository userBooks;
    private final BookRepository books;
    private final LibraryService library;

    public RecommendationService(MlClient ml, UserPreferencesRepository preferences, UserBookRepository userBooks,
                                 BookRepository books, LibraryService library) {
        this.ml = ml;
        this.preferences = preferences;
        this.userBooks = userBooks;
        this.books = books;
        this.library = library;
    }

    @Transactional(readOnly = true)
    public RecommendationFeed forUser(Long userId, int limit, boolean includeRead) {
        UserPreferences prefs = preferences.findByUserId(userId).orElse(null);
        boolean strict = prefs != null && prefs.isStrictLevelFilter();
        MlDtos.RecommendResponse res = ml.recommend(
                new MlDtos.RecommendRequest(context(userId, prefs), limit, includeRead, strict, List.of()));
        return new RecommendationFeed(decorate(res.items(), userId), res.weights(), strict);
    }

    @Transactional(readOnly = true)
    public List<RecommendedBook> similar(Long bookId, Long userId, int limit) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book");
        }
        return decorate(ml.similar(new MlDtos.SimilarRequest(bookId, limit, List.of())), userId);
    }

    /** Why this book would (or would not) suit the user — shown on the book page. */
    @Transactional(readOnly = true)
    public RecommendedBook explain(Long bookId, Long userId) {
        if (!books.existsById(bookId)) {
            throw ApiException.notFound("Book");
        }
        UserPreferences prefs = preferences.findByUserId(userId).orElse(null);
        List<RecommendedBook> out = decorate(List.of(ml.explain(new MlDtos.ExplainRequest(context(userId, prefs), bookId))), userId);
        return out.isEmpty() ? null : out.get(0);
    }

    /**
     * "Because you read X": books similar to one the reader recently enjoyed. The seed is, in order of preference,
     * the most recently finished book rated 4–5, then the most recently finished book not rated 1–2, then the book
     * they are reading now. Books rated 1–2 and dropped books are never seeds. Everything on the reader's shelves
     * is excluded from the results.
     */
    @Transactional(readOnly = true)
    public BecauseYouRead becauseYouRead(Long userId, int limit) {
        List<UserBook> library = userBooks.findAllByUserId(userId);
        Optional<Seed> seed = chooseSeed(library);
        if (seed.isEmpty()) {
            return new BecauseYouRead(null, null, List.of());
        }
        UserBook s = seed.get().entry();
        List<Long> shelved = library.stream().map(ub -> ub.getBook().getId()).toList();
        List<MlDtos.Recommendation> ranked;
        try {
            ranked = ml.similar(new MlDtos.SimilarRequest(s.getBook().getId(), limit, shelved));
        } catch (ApiException e) {
            if (e.getStatus() != HttpStatus.NOT_FOUND) {
                throw e;
            }
            ranked = List.of(); // seed added after the engine's index was built
        }
        return new BecauseYouRead(BookSummary.from(s.getBook(), LibraryService.shelfRefOf(s)),
                seed.get().kind(), decorate(ranked, userId));
    }

    record Seed(UserBook entry, String kind) {
    }

    static Optional<Seed> chooseSeed(List<UserBook> library) {
        Comparator<UserBook> recentFirst = Comparator
                .comparing((UserBook ub) -> Optional.ofNullable(ub.getFinishedAt()).orElse(LocalDate.MIN))
                .thenComparing(ub -> Optional.ofNullable(ub.getUpdatedAt()).orElse(Instant.MIN))
                .reversed();
        List<UserBook> read = library.stream().filter(ub -> ub.getStatus() == ReadingStatus.READ).sorted(recentFirst).toList();
        Optional<UserBook> loved = read.stream().filter(ub -> ub.getRating() != null && ub.getRating() >= 4).findFirst();
        if (loved.isPresent()) {
            return Optional.of(new Seed(loved.get(), "LOVED"));
        }
        Optional<UserBook> finished = read.stream().filter(ub -> ub.getRating() == null || ub.getRating() >= 3).findFirst();
        if (finished.isPresent()) {
            return Optional.of(new Seed(finished.get(), "READ"));
        }
        return library.stream().filter(ub -> ub.getStatus() == ReadingStatus.CURRENTLY_READING).sorted(recentFirst)
                .findFirst().map(ub -> new Seed(ub, "READING"));
    }

    // ------------------------------------------------------------------------------------------------ helpers

    UserContext context(Long userId, UserPreferences prefs) {
        List<Interaction> interactions = userBooks.findInteractions(userId).stream()
                .map(row -> new Interaction((Long) row[0], ((ReadingStatus) row[1]).name(), (Integer) row[2]))
                .toList();
        if (prefs == null) {
            return new UserContext(null, List.of(), List.of(), null, interactions);
        }
        return new UserContext(
                prefs.getReadingLevel() == null ? null : prefs.getReadingLevel().name(),
                prefs.getFavouriteGenres().stream().map(Genre::getSlug).sorted().toList(),
                prefs.getFavouriteAuthors().stream().map(Author::getNormalizedName).sorted().toList(),
                prefs.getPreferredLength() == null ? null : prefs.getPreferredLength().name(),
                interactions);
    }

    /** Ranked ids -> cards, in the engine's order. Ids no longer in the catalogue are skipped. */
    private List<RecommendedBook> decorate(Collection<MlDtos.Recommendation> ranked, Long userId) {
        List<Long> ids = ranked.stream().map(MlDtos.Recommendation::bookId).toList();
        Map<Long, Book> byId = books.findByIdIn(ids).stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        Map<Long, ShelfRef> shelf = library.shelfFor(userId, ids);
        return ranked.stream()
                .filter(r -> byId.containsKey(r.bookId()))
                .map(r -> new RecommendedBook(
                        BookSummary.from(byId.get(r.bookId()), shelf.get(r.bookId())),
                        r.score(),
                        r.signals(),
                        r.reasons().stream().map(x -> new Reason(x.signal(), x.text(), x.evidenceBookId())).toList()))
                .toList();
    }
}
