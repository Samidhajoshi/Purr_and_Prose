package com.purrprose.preference;

import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OnboardingIntegrationTest extends ApiTestSupport {

    String token;
    Genre fantasy, mystery;
    Author tolkien;
    Book hobbit;

    @BeforeEach
    void setUp() throws Exception {
        token = newUser();
        fantasy = genre("Fantasy", "fantasy");
        mystery = genre("Mystery", "mystery");
        tolkien = author("J.R.R. Tolkien");
        hobbit = save(book("The Hobbit", tolkien, fantasy));
    }

    @Test
    void onboardingRequiresALevelAndAGenre() throws Exception {
        mvc.perform(post("/api/onboarding").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"preferences\":{\"genreIds\":[]}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
    }

    @Test
    void onboardingSavesEverythingAndCompletesTheProfile() throws Exception {
        String body = """
                {"preferences": {
                   "readingLevel": "MEDIUM", "preferredLength": "SHORT", "yearlyGoalBooks": 24,
                   "readingGoalNote": "More classics", "genreIds": [%d, %d],
                   "authorIds": [%d], "newAuthorNames": ["j. r. r. tolkien", "Ursula K. Le Guin"]},
                 "readBooks": [{"bookId": %d, "rating": 5}]}
                """.formatted(fantasy.getId(), mystery.getId(), tolkien.getId(), hobbit.getId());

        mvc.perform(post("/api/onboarding").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.onboardingCompleted").value(true))
                .andExpect(jsonPath("$.data.preferences.readingLevel").value("MEDIUM"))
                .andExpect(jsonPath("$.data.preferences.favouriteGenres.length()").value(2))
                // "j. r. r. tolkien" matched the existing author; Le Guin was created.
                .andExpect(jsonPath("$.data.preferences.favouriteAuthors.length()").value(2));

        assertThat(jdbc.queryForObject("select count(*) from authors", Integer.class)).isEqualTo(2);

        mvc.perform(get("/api/library").header("Authorization", token))
                .andExpect(jsonPath("$.data.entries.items[0].status").value("READ"))
                .andExpect(jsonPath("$.data.entries.items[0].rating").value(5))
                .andExpect(jsonPath("$.data.entries.items[0].fromOnboarding").value(true))
                .andExpect(jsonPath("$.data.entries.items[0].finishedAt").doesNotExist());

        mvc.perform(get("/api/users/me").header("Authorization", token))
                .andExpect(jsonPath("$.data.onboardingCompleted").value(true));
    }

    @Test
    void preferencesCanBeChangedLaterAndAreFullyReplaced() throws Exception {
        mvc.perform(put("/api/preferences").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"readingLevel\":\"BEGINNER\",\"genreIds\":[" + fantasy.getId() + "],\"strictLevelFilter\":true}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/preferences").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"readingLevel\":\"ADVANCED\",\"genreIds\":[" + mystery.getId() + "]}"))
                .andExpect(jsonPath("$.data.readingLevel").value("ADVANCED"))
                .andExpect(jsonPath("$.data.strictLevelFilter").value(false))
                .andExpect(jsonPath("$.data.favouriteGenres[0].slug").value("mystery"))
                .andExpect(jsonPath("$.data.favouriteGenres.length()").value(1))
                .andExpect(jsonPath("$.data.preferredLength").value("ANY"));
    }

    @Test
    void unknownGenreIsRejected() throws Exception {
        mvc.perform(put("/api/preferences").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"readingLevel\":\"BEGINNER\",\"genreIds\":[987654]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("UNKNOWN_GENRE"));
    }

    @Test
    void onboardingSkipsBooksAlreadyOnAShelf() throws Exception {
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + hobbit.getId() + ",\"status\":\"CURRENTLY_READING\"}"));
        String body = "{\"preferences\":{\"readingLevel\":\"MEDIUM\",\"genreIds\":[" + fantasy.getId() + "]},"
                + "\"readBooks\":[{\"bookId\":" + hobbit.getId() + "}]}";
        mvc.perform(post("/api/onboarding").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(get("/api/library").header("Authorization", token))
                .andExpect(jsonPath("$.data.entries.items.length()").value(1))
                .andExpect(jsonPath("$.data.entries.items[0].status").value("CURRENTLY_READING"));
    }
}
