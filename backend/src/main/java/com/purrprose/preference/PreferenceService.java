package com.purrprose.preference;

import com.purrprose.book.Author;
import com.purrprose.book.AuthorRepository;
import com.purrprose.book.Genre;
import com.purrprose.book.GenreRepository;
import com.purrprose.book.TextNormalizer;
import com.purrprose.common.exception.ApiException;
import com.purrprose.library.LibraryService;
import com.purrprose.preference.dto.PreferenceDtos.OnboardingRequest;
import com.purrprose.preference.dto.PreferenceDtos.PreferencesDto;
import com.purrprose.preference.dto.PreferenceDtos.ReadBook;
import com.purrprose.preference.dto.PreferenceDtos.UpdatePreferences;
import com.purrprose.user.User;
import com.purrprose.user.UserRepository;
import com.purrprose.user.dto.UserDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class PreferenceService {

    private final UserPreferencesRepository preferences;
    private final GenreRepository genres;
    private final AuthorRepository authors;
    private final UserRepository users;
    private final LibraryService library;

    public PreferenceService(UserPreferencesRepository preferences, GenreRepository genres, AuthorRepository authors,
                             UserRepository users, LibraryService library) {
        this.preferences = preferences;
        this.genres = genres;
        this.authors = authors;
        this.users = users;
        this.library = library;
    }

    @Transactional(readOnly = true)
    public PreferencesDto get(Long userId) {
        return PreferencesDto.from(load(userId));
    }

    @Transactional
    public PreferencesDto update(Long userId, UpdatePreferences req) {
        UserPreferences p = load(userId);
        p.setReadingLevel(req.readingLevel());
        p.setPreferredLength(req.preferredLength());
        p.setYearlyGoalBooks(req.yearlyGoalBooks());
        p.setReadingGoalNote(req.readingGoalNote() == null || req.readingGoalNote().isBlank() ? null : req.readingGoalNote().strip());
        p.setStrictLevelFilter(req.strictLevelFilter());

        List<Genre> chosenGenres = genres.findByIdIn(req.genreIds());
        if (chosenGenres.size() != req.genreIds().size()) {
            throw ApiException.badRequest("UNKNOWN_GENRE", "One of the selected genres does not exist.");
        }
        p.getFavouriteGenres().clear();
        p.getFavouriteGenres().addAll(chosenGenres);

        p.getFavouriteAuthors().clear();
        p.getFavouriteAuthors().addAll(resolveAuthors(req.authorIds(), req.newAuthorNames()));
        return PreferencesDto.from(p);
    }

    /** Saves preferences and already-read books in one transaction, then marks onboarding complete. */
    @Transactional
    public OnboardingResult completeOnboarding(Long userId, OnboardingRequest req) {
        PreferencesDto prefs = update(userId, req.preferences());
        for (ReadBook rb : req.readBooks()) {
            library.addFromOnboarding(userId, rb.bookId(), rb.rating());
        }
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        user.setOnboardingCompleted(true);
        return new OnboardingResult(UserDto.from(user), prefs);
    }

    public record OnboardingResult(UserDto user, PreferencesDto preferences) {
    }

    private Set<Author> resolveAuthors(Set<Long> ids, List<String> newNames) {
        Set<Author> out = new LinkedHashSet<>();
        if (!ids.isEmpty()) {
            List<Author> found = authors.findByIdIn(ids);
            if (found.size() != ids.size()) {
                throw ApiException.badRequest("UNKNOWN_AUTHOR", "One of the selected authors does not exist.");
            }
            out.addAll(found);
        }
        for (String name : newNames) {
            String normalized = TextNormalizer.author(name);
            if (normalized.isEmpty()) {
                continue;
            }
            // A typed name may match a catalogue author ("j.r.r. tolkien"); otherwise remember it for later matching.
            out.add(authors.findByNormalizedName(normalized).orElseGet(() -> authors.save(new Author(name.strip()))));
        }
        return out;
    }

    private UserPreferences load(Long userId) {
        return preferences.findById(userId).orElseThrow(() -> ApiException.notFound("Preferences"));
    }
}
