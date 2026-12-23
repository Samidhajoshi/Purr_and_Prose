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
import com.purrprose.library.UserBookRepository;
import com.purrprose.ml.MlClient;
import com.purrprose.ml.MlDtos;
import com.purrprose.ml.MlDtos.Interaction;
import com.purrprose.ml.MlDtos.UserContext;
import com.purrprose.preference.UserPreferences;
import com.purrprose.preference.UserPreferencesRepository;
import com.purrprose.recommendation.dto.RecommendationDtos.Reason;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendationFeed;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendedBook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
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
