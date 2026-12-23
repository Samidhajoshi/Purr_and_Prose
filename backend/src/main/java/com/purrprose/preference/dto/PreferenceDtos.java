package com.purrprose.preference.dto;

import com.purrprose.book.dto.BookDtos.AuthorRef;
import com.purrprose.book.dto.BookDtos.GenreRef;
import com.purrprose.preference.PreferredLength;
import com.purrprose.preference.ReadingLevel;
import com.purrprose.preference.UserPreferences;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class PreferenceDtos {

    private PreferenceDtos() {
    }

    public record PreferencesDto(
            String readingLevel,
            String preferredLength,
            Integer yearlyGoalBooks,
            String readingGoalNote,
            boolean strictLevelFilter,
            List<GenreRef> favouriteGenres,
            List<AuthorRef> favouriteAuthors) {

        public static PreferencesDto from(UserPreferences p) {
            return new PreferencesDto(
                    p.getReadingLevel() == null ? null : p.getReadingLevel().name(),
                    p.getPreferredLength().name(),
                    p.getYearlyGoalBooks(),
                    p.getReadingGoalNote(),
                    p.isStrictLevelFilter(),
                    p.getFavouriteGenres().stream().map(GenreRef::from)
                            .sorted(Comparator.comparing(GenreRef::name)).toList(),
                    p.getFavouriteAuthors().stream().map(AuthorRef::from)
                            .sorted(Comparator.comparing(AuthorRef::name)).toList());
        }
    }

    /**
     * PUT /api/preferences (full replacement). Favourite authors are either existing catalogue authors
     * ({@code authorIds}) or names typed in by the reader ({@code newAuthorNames}), which are matched by normalised
     * name or created.
     */
    public record UpdatePreferences(
            @NotNull(message = "Please pick a reading level") ReadingLevel readingLevel,
            PreferredLength preferredLength,
            @Min(1) @Max(1000) Integer yearlyGoalBooks,
            @Size(max = 500) String readingGoalNote,
            boolean strictLevelFilter,
            @NotEmpty(message = "Pick at least one genre") @Size(max = 14) Set<Long> genreIds,
            @Size(max = 30) Set<Long> authorIds,
            @Size(max = 10) List<@NotBlank @Size(max = 255) String> newAuthorNames) {

        public UpdatePreferences {
            preferredLength = preferredLength == null ? PreferredLength.ANY : preferredLength;
            authorIds = authorIds == null ? Set.of() : authorIds;
            newAuthorNames = newAuthorNames == null ? List.of() : newAuthorNames;
        }
    }

    public record ReadBook(@NotNull Long bookId, @Min(1) @Max(5) Integer rating) {
    }

    /** POST /api/onboarding: preferences plus books already read, saved together. */
    public record OnboardingRequest(
            @NotNull @Valid UpdatePreferences preferences,
            @Size(max = 50) List<@Valid ReadBook> readBooks) {

        public OnboardingRequest {
            readBooks = readBooks == null ? List.of() : readBooks;
        }
    }
}
