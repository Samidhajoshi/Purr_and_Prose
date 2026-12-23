package com.purrprose.library;

import com.purrprose.book.Book;
import com.purrprose.book.BookRepository;
import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.book.dto.BookDtos.ShelfRef;
import com.purrprose.common.PageResponse;
import com.purrprose.common.exception.ApiException;
import com.purrprose.library.dto.LibraryEntryDto;
import com.purrprose.library.dto.LibraryRequests.EntryFields;
import com.purrprose.user.User;
import com.purrprose.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The personal library. Rules enforced here (not just in the UI):
 * <ul>
 *   <li>one entry per user and book (also a UNIQUE constraint);</li>
 *   <li>ratings only on books marked READ; leaving READ clears the rating;</li>
 *   <li>dates cannot be in the future, and finished cannot precede started;</li>
 *   <li>status changes fill sensible defaults: starting a book sets startedAt to today, finishing sets finishedAt
 *       and 100% progress, and WANT_TO_READ resets progress and dates.</li>
 * </ul>
 * Users can only see or change their own entries: other users' ids return 404, not 403, so ids leak nothing.
 */
@Service
public class LibraryService {

    private final UserBookRepository entries;
    private final BookRepository books;
    private final UserRepository users;
    private final Clock clock;

    public LibraryService(UserBookRepository entries, BookRepository books, UserRepository users, Clock clock) {
        this.entries = entries;
        this.books = books;
        this.users = users;
        this.clock = clock;
    }

    public record LibraryPage(PageResponse<LibraryEntryDto> entries, Map<ReadingStatus, Long> counts) {
    }

    @Transactional(readOnly = true)
    public LibraryPage list(Long userId, ReadingStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by("id")));
        Page<UserBook> result = status == null
                ? entries.findByUserId(userId, pageable)
                : entries.findByUserIdAndStatus(userId, status, pageable);
        PageResponse<LibraryEntryDto> dtos = PageResponse.of(result, ub -> LibraryEntryDto.from(ub, summary(ub)));
        return new LibraryPage(dtos, counts(userId));
    }

    @Transactional(readOnly = true)
    public Map<ReadingStatus, Long> counts(Long userId) {
        Map<ReadingStatus, Long> counts = new EnumMap<>(ReadingStatus.class);
        for (ReadingStatus s : ReadingStatus.values()) {
            counts.put(s, 0L);
        }
        for (Object[] row : entries.countByStatus(userId)) {
            counts.put((ReadingStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    @Transactional
    public LibraryEntryDto add(Long userId, Long bookId, EntryFields fields) {
        return LibraryEntryDto.from(addEntry(userId, bookId, fields, false), null);
    }

    /** Used by onboarding: "books I have already read", with no reliable dates. */
    @Transactional
    public UserBook addFromOnboarding(Long userId, Long bookId, Integer rating) {
        return entries.findByUserIdAndBookId(userId, bookId).orElseGet(() ->
                addEntry(userId, bookId, new EntryFields(ReadingStatus.READ, rating, null, 100, null, null), true));
    }

    private UserBook addEntry(Long userId, Long bookId, EntryFields fields, boolean fromOnboarding) {
        Book book = books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book"));
        if (entries.existsByUserIdAndBookId(userId, bookId)) {
            throw alreadyOnShelf();
        }
        User user = users.getReferenceById(userId);
        UserBook entry = new UserBook(user, book, fields.status());
        entry.setFromOnboarding(fromOnboarding);
        apply(entry, fields);
        try {
            return entries.saveAndFlush(entry);
        } catch (DataIntegrityViolationException race) {   // concurrent double-click
            throw alreadyOnShelf();
        }
    }

    @Transactional
    public LibraryEntryDto update(Long userId, Long entryId, EntryFields fields) {
        UserBook entry = own(userId, entryId);
        apply(entry, fields);
        entries.flush();   // surface constraint violations here, and refresh updatedAt
        return LibraryEntryDto.from(entry, null);
    }

    @Transactional
    public void remove(Long userId, Long entryId) {
        entries.delete(own(userId, entryId));
    }

    /** Shelf state for a set of books, for decorating search results. */
    @Transactional(readOnly = true)
    public Map<Long, ShelfRef> shelfFor(Long userId, Collection<Long> bookIds) {
        if (userId == null || bookIds.isEmpty()) {
            return Map.of();
        }
        return entries.findByUserIdAndBookIdIn(userId, bookIds).stream()
                .collect(Collectors.toMap(ub -> ub.getBook().getId(), LibraryService::shelfRef, (a, b) -> a));
    }

    @Transactional(readOnly = true)
    public LibraryEntryDto entryForBook(Long userId, Long bookId) {
        return entries.findByUserIdAndBookId(userId, bookId).map(ub -> LibraryEntryDto.from(ub, null)).orElse(null);
    }

    // ------------------------------------------------------------------ rules

    void apply(UserBook entry, EntryFields f) {
        LocalDate today = LocalDate.now(clock);
        ReadingStatus status = f.status();
        Integer rating = f.rating();
        LocalDate started = f.startedAt();
        LocalDate finished = f.finishedAt();
        int progress = f.progressPercent() == null ? entry.getProgressPercent() : f.progressPercent();

        if (rating != null && status != ReadingStatus.READ) {
            throw ApiException.badRequest("RATING_REQUIRES_READ", "You can rate a book once you have marked it as read.");
        }
        if ((started != null && started.isAfter(today)) || (finished != null && finished.isAfter(today))) {
            throw ApiException.badRequest("DATE_IN_FUTURE", "Reading dates cannot be in the future.");
        }

        switch (status) {
            case WANT_TO_READ -> {
                started = null;
                finished = null;
                progress = 0;
            }
            case CURRENTLY_READING -> {
                if (started == null) {
                    started = today;
                }
                finished = null;
                progress = Math.min(progress, 99);
            }
            case READ -> {
                if (finished == null && !entry.isFromOnboarding()) {
                    finished = today;
                }
                progress = 100;
            }
            case DROPPED -> {
                // keep whatever progress and dates the reader had
            }
        }
        if (started != null && finished != null && finished.isBefore(started)) {
            throw ApiException.badRequest("DATES_OUT_OF_ORDER", "The finish date cannot be before the start date.");
        }

        entry.setStatus(status);
        entry.setRating(status == ReadingStatus.READ ? rating : null);
        entry.setNotes(f.notes() == null || f.notes().isBlank() ? null : f.notes().strip());
        entry.setProgressPercent(progress);
        entry.setStartedAt(started);
        entry.setFinishedAt(finished);
    }

    private UserBook own(Long userId, Long entryId) {
        return entries.findByIdAndUserId(entryId, userId).orElseThrow(() -> ApiException.notFound("Library entry"));
    }

    private static ApiException alreadyOnShelf() {
        return ApiException.conflict("ALREADY_IN_LIBRARY", "That book is already on one of your shelves.");
    }

    /** Shelf state of an entry, for other packages that already hold the entity. */
    public static ShelfRef shelfRefOf(UserBook ub) {
        return shelfRef(ub);
    }

    static ShelfRef shelfRef(UserBook ub) {
        return new ShelfRef(ub.getId(), ub.getStatus().name(), ub.getProgressPercent(), ub.getRating());
    }

    private static BookSummary summary(UserBook ub) {
        return BookSummary.from(ub.getBook(), shelfRef(ub));
    }
}
