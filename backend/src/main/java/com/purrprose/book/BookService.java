package com.purrprose.book;

import com.purrprose.book.dto.BookDtos.AuthorRef;
import com.purrprose.book.dto.BookDtos.BookDetail;
import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.book.dto.BookDtos.GenreRef;
import com.purrprose.book.dto.BookDtos.ShelfRef;
import com.purrprose.book.search.BookQueryService;
import com.purrprose.book.search.BookSearchCriteria;
import com.purrprose.common.PageResponse;
import com.purrprose.common.exception.ApiException;
import com.purrprose.library.LibraryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class BookService {

    private static final int AUTHOR_SUGGESTIONS = 10;
    private static final int MORE_BY_AUTHORS = 6;

    private final BookQueryService query;
    private final BookRepository books;
    private final GenreRepository genres;
    private final AuthorRepository authors;
    private final LibraryService library;

    public BookService(BookQueryService query, BookRepository books, GenreRepository genres,
                       AuthorRepository authors, LibraryService library) {
        this.query = query;
        this.books = books;
        this.genres = genres;
        this.authors = authors;
        this.library = library;
    }

    @Transactional(readOnly = true)
    public PageResponse<BookSummary> search(BookSearchCriteria criteria, Long userId) {
        Page<Book> page = query.search(criteria, userId);
        Map<Long, ShelfRef> shelf = library.shelfFor(userId, page.getContent().stream().map(Book::getId).toList());
        return PageResponse.of(page, b -> BookSummary.from(b, shelf.get(b.getId())));
    }

    @Transactional(readOnly = true)
    public BookDetail detail(Long bookId, Long userId) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book"));
        List<Book> sameAuthors = book.getAuthors().isEmpty() ? List.of()
                : books.findByAnyAuthor(book.getAuthors(), bookId, PageRequest.of(0, MORE_BY_AUTHORS));
        Map<Long, ShelfRef> shelf = library.shelfFor(userId, sameAuthors.stream().map(Book::getId).toList());
        List<BookSummary> more = sameAuthors.stream().map(b -> BookSummary.from(b, shelf.get(b.getId()))).toList();
        return BookDetail.from(book, library.entryForBook(userId, bookId), more);
    }

    @Transactional(readOnly = true)
    public List<GenreRef> genres() {
        return genres.findAllByOrderByNameAsc().stream().map(GenreRef::from).toList();
    }

    public record AuthorSuggestion(Long id, String name, long bookCount) {
    }

    @Transactional(readOnly = true)
    public List<AuthorSuggestion> suggestAuthors(String q) {
        String normalized = TextNormalizer.author(q);
        if (normalized.length() < 2) {
            return List.of();
        }
        return authors.searchWithBookCounts(normalized, PageRequest.of(0, AUTHOR_SUGGESTIONS)).stream()
                .map(row -> {
                    AuthorRef a = AuthorRef.from((Author) row[0]);
                    return new AuthorSuggestion(a.id(), a.name(), (Long) row[1]);
                })
                .toList();
    }
}
