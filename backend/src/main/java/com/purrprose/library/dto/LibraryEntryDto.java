package com.purrprose.library.dto;

import com.purrprose.book.dto.BookDtos.BookSummary;
import com.purrprose.library.UserBook;

import java.time.Instant;
import java.time.LocalDate;

/** A shelf entry. {@code book} is included in list responses and omitted inside a book's own detail view. */
public record LibraryEntryDto(
        Long id,
        Long bookId,
        String status,
        Integer rating,
        String notes,
        int progressPercent,
        LocalDate startedAt,
        LocalDate finishedAt,
        boolean fromOnboarding,
        Instant addedAt,
        Instant updatedAt,
        BookSummary book) {

    public static LibraryEntryDto from(UserBook ub, BookSummary book) {
        return new LibraryEntryDto(ub.getId(), ub.getBook().getId(), ub.getStatus().name(), ub.getRating(), ub.getNotes(),
                ub.getProgressPercent(), ub.getStartedAt(), ub.getFinishedAt(), ub.isFromOnboarding(),
                ub.getCreatedAt(), ub.getUpdatedAt(), book);
    }
}
