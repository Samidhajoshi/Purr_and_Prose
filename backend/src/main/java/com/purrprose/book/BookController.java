package com.purrprose.book;

import com.purrprose.book.dto.BookDtos.BookDetail;
import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.book.dto.BookDtos.GenreRef;
import com.purrprose.book.search.BookSearchCriteria;
import com.purrprose.common.ApiResponse;
import com.purrprose.common.PageResponse;
import com.purrprose.common.exception.ApiException;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@Validated
public class BookController {

    private final BookService books;

    public BookController(BookService books) {
        this.books = books;
    }

    /** Browse the catalogue with filters. Example: /api/books?genre=fantasy&level=MEDIUM&sort=RATING&page=0 */
    @GetMapping("/books")
    public ApiResponse<PageResponse<BookSummary>> browse(@Valid @ModelAttribute BookSearchCriteria criteria,
                                                         @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(books.search(criteria, user.id()));
    }

    /** Text search (title, author or ISBN), with the same filters. q is required; default sort is relevance. */
    @GetMapping("/books/search")
    public ApiResponse<PageResponse<BookSummary>> search(@Valid @ModelAttribute BookSearchCriteria criteria,
                                                         @AuthenticationPrincipal UserPrincipal user) {
        if (criteria.q() == null) {
            throw ApiException.badRequest("QUERY_REQUIRED", "Type something to search for.");
        }
        return ApiResponse.ok(books.search(criteria, user.id()));
    }

    @GetMapping("/books/{id}")
    public ApiResponse<BookDetail> detail(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(books.detail(id, user.id()));
    }

    @GetMapping("/genres")
    public ApiResponse<List<GenreRef>> genres() {
        return ApiResponse.ok(books.genres());
    }

    /** Author autocomplete for onboarding and filters. */
    @GetMapping("/authors")
    public ApiResponse<List<BookService.AuthorSuggestion>> authors(@RequestParam @Size(max = 100) String q) {
        return ApiResponse.ok(books.suggestAuthors(q));
    }
}
