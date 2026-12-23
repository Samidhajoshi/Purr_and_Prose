package com.purrprose.library.dto;

import com.purrprose.library.ReadingStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public final class LibraryRequests {

    private LibraryRequests() {
    }

    /** POST /api/library */
    public record AddEntry(
            @NotNull Long bookId,
            @NotNull ReadingStatus status,
            @Min(1) @Max(5) Integer rating,
            @Size(max = 5000) String notes,
            @Min(0) @Max(100) Integer progressPercent,
            LocalDate startedAt,
            LocalDate finishedAt) {

        public EntryFields fields() {
            return new EntryFields(status, rating, notes, progressPercent, startedAt, finishedAt);
        }
    }

    /** PUT /api/library/{id}: replaces all editable fields (send the full entry). */
    public record UpdateEntry(
            @NotNull ReadingStatus status,
            @Min(1) @Max(5) Integer rating,
            @Size(max = 5000) String notes,
            @Min(0) @Max(100) Integer progressPercent,
            LocalDate startedAt,
            LocalDate finishedAt) {

        public EntryFields fields() {
            return new EntryFields(status, rating, notes, progressPercent, startedAt, finishedAt);
        }
    }

    /** The editable fields, shared by add and update. */
    public record EntryFields(ReadingStatus status, Integer rating, String notes, Integer progressPercent,
                              LocalDate startedAt, LocalDate finishedAt) {
    }
}
