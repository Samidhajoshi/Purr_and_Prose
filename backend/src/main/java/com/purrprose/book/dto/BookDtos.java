package com.purrprose.book.dto;

import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.library.dto.LibraryEntryDto;

import java.math.BigDecimal;
import java.util.List;

/** Read models for books. Built from entities inside a transaction (collections are lazy). */
public final class BookDtos {

    private BookDtos() {
    }

    public record AuthorRef(Long id, String name) {
        public static AuthorRef from(Author a) {
            return new AuthorRef(a.getId(), a.getName());
        }
    }

    public record GenreRef(Long id, String name, String slug) {
        public static GenreRef from(Genre g) {
            return new GenreRef(g.getId(), g.getName(), g.getSlug());
        }
    }

    /** Reading level as displayed: null level means "not yet classified". */
    public record LevelInfo(String level, String source, BigDecimal confidence) {
        public static LevelInfo from(Book b) {
            return new LevelInfo(
                    b.getReadingLevel() == null ? null : b.getReadingLevel().name(),
                    b.getReadingLevelSource() == null ? null : b.getReadingLevelSource().name(),
                    b.getReadingLevelConfidence());
        }
    }

    /** The caller's shelf entry for a book, if any (lets cards show "Read", "Reading 40%" etc.). */
    public record ShelfRef(Long entryId, String status, Integer progressPercent, Integer rating) {
    }

    public record BookSummary(
            Long id,
            String title,
            String subtitle,
            List<AuthorRef> authors,
            List<GenreRef> genres,
            String coverUrl,
            Integer publicationYear,
            Integer pageCount,
            BigDecimal averageRating,
            int ratingsCount,
            LevelInfo readingLevel,
            String shortDescription,
            ShelfRef shelf) {

        public static BookSummary from(Book b, ShelfRef shelf) {
            return new BookSummary(b.getId(), b.getTitle(), b.getSubtitle(),
                    b.getAuthors().stream().map(AuthorRef::from).toList(),
                    b.getGenres().stream().map(GenreRef::from).toList(),
                    b.getCoverUrl(), b.getPublicationYear(), b.getPageCount(),
                    b.getAverageRating(), b.getRatingsCount(), LevelInfo.from(b),
                    shorten(b.getDescription(), 220), shelf);
        }
    }

    public record BookDetail(
            Long id,
            String title,
            String subtitle,
            List<AuthorRef> authors,
            List<GenreRef> genres,
            String coverUrl,
            String description,
            String descriptionSource,
            String isbn10,
            String isbn13,
            Integer publicationYear,
            String publisher,
            Integer pageCount,
            String languageCode,
            BigDecimal averageRating,
            int ratingsCount,
            LevelInfo readingLevel,
            String openLibraryUrl,
            LibraryEntryDto libraryEntry,
            List<BookSummary> moreByAuthors) {

        public static BookDetail from(Book b, LibraryEntryDto entry, List<BookSummary> moreByAuthors) {
            return new BookDetail(b.getId(), b.getTitle(), b.getSubtitle(),
                    b.getAuthors().stream().map(AuthorRef::from).toList(),
                    b.getGenres().stream().map(GenreRef::from).toList(),
                    b.getCoverUrl(), b.getDescription(), b.getDescriptionSource(), b.getIsbn10(), b.getIsbn13(),
                    b.getPublicationYear(), b.getPublisher(), b.getPageCount(), b.getLanguageCode(),
                    b.getAverageRating(), b.getRatingsCount(), LevelInfo.from(b),
                    b.getOpenLibraryWorkId() == null ? null : "https://openlibrary.org/works/" + b.getOpenLibraryWorkId(),
                    entry, moreByAuthors);
        }
    }

    /** Cut at a word boundary and add an ellipsis. */
    public static String shorten(String text, int max) {
        if (text == null || text.length() <= max) {
            return text;
        }
        int cut = text.lastIndexOf(' ', max);
        return text.substring(0, cut > max / 2 ? cut : max).replaceAll("[\\s,;:.\\-]+$", "") + "…";
    }
}
