package com.purrprose.book.search;

import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.book.TextNormalizer;
import com.purrprose.library.ReadingStatus;
import com.purrprose.library.UserBook;
import com.purrprose.preference.PreferredLength;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Catalogue search with composable filters, built with the Criteria API so every filter combination
 * is one SQL query (plus one count query).
 *
 * <p>Relevance (when {@code q} is given) is a transparent additive score:
 * exact title 100, title prefix 60, title contains the phrase 30, plus up to 10 for popularity
 * (so books matched only by author are ordered by popularity).
 * Every query token must appear in the title or an author name (AND semantics), so
 * "tolkien hobbit" finds The Hobbit.
 */
@Service
public class BookQueryService {

    private final EntityManager em;

    public BookQueryService(EntityManager em) {
        this.em = em;
    }

    @Transactional(readOnly = true)
    public Page<Book> search(BookSearchCriteria c, Long userId) {
        CriteriaBuilder cb = em.getCriteriaBuilder();

        CriteriaQuery<Book> query = cb.createQuery(Book.class);
        Root<Book> book = query.from(Book.class);
        query.select(book).where(predicates(cb, query, book, c, userId)).orderBy(orders(cb, book, c));
        List<Book> items = em.createQuery(query)
                .setFirstResult(c.page() * c.size())
                .setMaxResults(c.size())
                .getResultList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Book> countRoot = countQuery.from(Book.class);
        countQuery.select(cb.count(countRoot)).where(predicates(cb, countQuery, countRoot, c, userId));
        long total = em.createQuery(countQuery).getSingleResult();

        return new PageImpl<>(items, PageRequest.of(c.page(), c.size()), total);
    }

    // ------------------------------------------------------------------ filters

    private Predicate[] predicates(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Book> book,
                                   BookSearchCriteria c, Long userId) {
        List<Predicate> p = new ArrayList<>();

        if (c.q() != null) {
            p.add(textPredicate(cb, query, book, c));
        }
        if (!c.genre().isEmpty()) {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<Book> b2 = sq.from(Book.class);
            Join<Book, Genre> g = b2.join("genres");
            sq.select(b2.get("id")).where(cb.equal(b2, book), g.get("slug").in(c.genre()));
            p.add(cb.exists(sq));
        }
        if (c.authorId() != null) {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<Book> b2 = sq.from(Book.class);
            Join<Book, Author> a = b2.join("authors");
            sq.select(b2.get("id")).where(cb.equal(b2, book), cb.equal(a.get("id"), c.authorId()));
            p.add(cb.exists(sq));
        }
        if (c.level() != null) {
            p.add(cb.equal(book.get("readingLevel"), c.level()));
        }
        if (c.yearFrom() != null) {
            p.add(cb.greaterThanOrEqualTo(book.get("publicationYear"), c.yearFrom()));
        }
        if (c.yearTo() != null) {
            p.add(cb.lessThanOrEqualTo(book.get("publicationYear"), c.yearTo()));
        }
        if (c.minRating() != null) {
            p.add(cb.greaterThanOrEqualTo(book.get("averageRating"), c.minRating()));
        }
        if (c.length() != null && c.length() != PreferredLength.ANY) {
            int[] range = BookSearchCriteria.pageRange(c.length());
            p.add(cb.between(book.get("pageCount"), range[0], range[1]));
        }
        if (c.readStatus() != BookSearchCriteria.ReadStatusFilter.ANY && userId != null) {
            Subquery<Long> sq = query.subquery(Long.class);
            Root<UserBook> ub = sq.from(UserBook.class);
            sq.select(ub.get("id")).where(
                    cb.equal(ub.get("book"), book),
                    cb.equal(ub.get("user").get("id"), userId),
                    cb.equal(ub.get("status"), ReadingStatus.READ));
            p.add(c.readStatus() == BookSearchCriteria.ReadStatusFilter.READ ? cb.exists(sq) : cb.not(cb.exists(sq)));
        }
        return p.toArray(Predicate[]::new);
    }

    private Predicate textPredicate(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Book> book, BookSearchCriteria c) {
        boolean isbnShaped = Isbn.looksLikeIsbn(c.q());
        if (c.searchIn() == BookSearchCriteria.SearchField.ISBN || (c.searchIn() == BookSearchCriteria.SearchField.ALL && isbnShaped)) {
            var variants = Isbn.variants(c.q());
            if (variants.isEmpty()) {
                return cb.disjunction(); // not an ISBN at all: no matches
            }
            return cb.or(book.get("isbn13").in(variants), book.get("isbn10").in(variants));
        }

        String[] tokens = tokens(c.q());
        if (tokens.length == 0) {
            return cb.disjunction();
        }
        List<Predicate> all = new ArrayList<>();
        for (String t : tokens) {
            Predicate inTitle = cb.like(book.get("normalizedTitle"), "%" + escape(t) + "%", '\\');
            Predicate inAuthor = authorLike(cb, query, book, t);
            all.add(switch (c.searchIn()) {
                case TITLE -> inTitle;
                case AUTHOR -> inAuthor;
                default -> cb.or(inTitle, inAuthor);
            });
        }
        return cb.and(all.toArray(Predicate[]::new));
    }

    private Predicate authorLike(CriteriaBuilder cb, CriteriaQuery<?> query, Root<Book> book, String token) {
        Subquery<Long> sq = query.subquery(Long.class);
        Root<Book> b2 = sq.from(Book.class);
        Join<Book, Author> a = b2.join("authors");
        sq.select(b2.get("id")).where(cb.equal(b2, book), cb.like(a.get("normalizedName"), "%" + escape(token) + "%", '\\'));
        return cb.exists(sq);
    }

    // ------------------------------------------------------------------ ordering

    private List<Order> orders(CriteriaBuilder cb, Root<Book> book, BookSearchCriteria c) {
        List<Order> o = new ArrayList<>();
        switch (c.sort()) {
            case RELEVANCE -> {
                o.add(cb.desc(relevance(cb, book, c)));
                o.add(cb.desc(book.get("popularityScore")));
            }
            case RATING -> {
                o.add(cb.desc(book.get("averageRating")));   // NULL sorts last in DESC on MySQL
                o.add(cb.desc(book.get("ratingsCount")));
            }
            case NEWEST -> o.add(cb.desc(book.get("publicationYear")));
            case TITLE -> o.add(cb.asc(book.get("normalizedTitle")));
            case POPULARITY -> o.add(cb.desc(book.get("popularityScore")));
        }
        o.add(cb.asc(book.get("id"))); // stable pagination
        return o;
    }

    private Expression<Double> relevance(CriteriaBuilder cb, Root<Book> book, BookSearchCriteria c) {
        String phrase = escape(TextNormalizer.title(c.q()));
        Expression<String> title = book.get("normalizedTitle");
        Expression<Double> titleScore = cb.<Double>selectCase()
                .when(cb.equal(title, TextNormalizer.title(c.q())), 100.0)
                .when(cb.like(title, phrase + "%", '\\'), 60.0)
                .when(cb.like(title, "%" + phrase + "%", '\\'), 30.0)
                .otherwise(0.0);
        Expression<Double> popularity = cb.prod(book.<Double>get("popularityScore"), 10.0);
        return cb.sum(titleScore, popularity);
        // Author matches are already required by the filter, so they don't change the order between results.
    }

    // ------------------------------------------------------------------ helpers

    /** Words too common to filter on (titles are stored without a leading article, so "the" would never match). */
    private static final Set<String> STOP_WORDS = Set.of("the", "a", "an", "of", "and", "to", "in", "on");

    static String[] tokens(String q) {
        List<String> words = Arrays.stream(TextNormalizer.basic(q).split(" ")).filter(t -> !t.isBlank()).toList();
        List<String> meaningful = words.stream().filter(w -> !STOP_WORDS.contains(w)).toList();
        return (meaningful.isEmpty() ? words : meaningful).stream().limit(8).toArray(String[]::new);
    }

    /** Escape LIKE wildcards in user input. */
    static String escape(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
