package com.purrprose.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.book.LevelSource;
import com.purrprose.preference.ReadingLevel;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Statistics must be derived from the reader's own entries, and nothing else. */
class AnalyticsIntegrationTest extends ApiTestSupport {

    Book hobbit, silmarillion, orient, emma;
    Genre fantasy, mystery;
    Author tolkien;

    @BeforeEach
    void catalogue() {
        fantasy = genre("Fantasy", "fantasy");
        mystery = genre("Mystery", "mystery");
        tolkien = author("J.R.R. Tolkien");
        hobbit = save(book("The Hobbit", tolkien, fantasy).withPages(310)
                .withLevel(ReadingLevel.BEGINNER, LevelSource.AUTOMATIC, new BigDecimal("0.800")));
        silmarillion = save(book("The Silmarillion", tolkien, fantasy).withPages(365));
        orient = save(book("Murder on the Orient Express", author("Agatha Christie"), mystery).withPages(256));
        emma = save(book("Emma", author("Jane Austen")));
    }

    /**
     * Library used by every test: The Hobbit read during onboarding (rated 5, no finish date), The Silmarillion
     * finished today (rated 3), Orient Express being read, Emma wanted. Goal: 24 books a year.
     */
    private String reader() throws Exception {
        String token = newUser();
        mvc.perform(post("/api/onboarding").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"preferences": {"readingLevel": "MEDIUM", "yearlyGoalBooks": 24, "genreIds": [%d]},
                         "readBooks": [{"bookId": %d, "rating": 5}]}
                        """.formatted(fantasy.getId(), hobbit.getId()))).andExpect(status().isOk());
        shelve(token, silmarillion, "READ", 3);
        shelve(token, orient, "CURRENTLY_READING", null);
        shelve(token, emma, "WANT_TO_READ", null);
        return token;
    }

    private void shelve(String token, Book b, String status, Integer rating) throws Exception {
        Map<String, Object> body = rating == null ? Map.of("bookId", b.getId(), "status", status)
                : Map.of("bookId", b.getId(), "status", status, "rating", rating);
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isCreated());
    }

    @Test
    void overviewCountsShelvesGoalPagesRatingsAndMilestones() throws Exception {
        String token = reader();
        JsonNode d = body(get("/api/analytics/overview").header("Authorization", token)).get("data");

        assertThat(d.at("/shelves/read").asInt()).isEqualTo(2);
        assertThat(d.at("/shelves/currentlyReading").asInt()).isEqualTo(1);
        assertThat(d.at("/shelves/wantToRead").asInt()).isEqualTo(1);
        assertThat(d.at("/shelves/total").asInt()).isEqualTo(4);

        // Only The Silmarillion has a finish date; the onboarding book cannot be placed in a year.
        assertThat(d.at("/goal/target").asInt()).isEqualTo(24);
        assertThat(d.at("/goal/readThisYear").asInt()).isEqualTo(1);
        assertThat(d.at("/goal/year").asInt()).isEqualTo(LocalDate.now().getYear());
        assertThat(d.get("undatedRead").asInt()).isEqualTo(1);

        assertThat(d.get("pagesRead").asLong()).isEqualTo(310 + 365);
        assertThat(d.get("booksWithPages").asInt()).isEqualTo(2);
        assertThat(d.get("averageRatingGiven").asDouble()).isEqualTo(4.0);
        assertThat(d.get("ratedCount").asInt()).isEqualTo(2);

        assertThat(d.at("/milestones/0/code").asText()).isEqualTo("READ_1");
        assertThat(d.at("/milestones/0/achieved").asBoolean()).isTrue();
        assertThat(d.at("/milestones/1/achieved").asBoolean()).isFalse();
    }

    @Test
    void tasteComesFromReadBooksOnly() throws Exception {
        String token = reader();
        JsonNode d = body(get("/api/analytics/genres").header("Authorization", token)).get("data");

        assertThat(d.get("basedOnBooks").asInt()).isEqualTo(2);
        // Orient Express (reading) and Emma (wanted) are not part of the taste profile.
        assertThat(d.get("genres")).hasSize(1);
        assertThat(d.at("/genres/0/slug").asText()).isEqualTo("fantasy");
        assertThat(d.at("/genres/0/count").asInt()).isEqualTo(2);
        assertThat(d.at("/genres/0/averageRating").asDouble()).isEqualTo(4.0);
        assertThat(d.at("/authors/0/name").asText()).isEqualTo("J.R.R. Tolkien");
        assertThat(d.at("/authors/0/count").asInt()).isEqualTo(2);

        Map<String, Integer> levels = new java.util.HashMap<>();
        d.get("levels").forEach(l -> levels.put(l.get("level").asText(), l.get("count").asInt()));
        assertThat(levels).containsEntry("BEGINNER", 1).containsEntry("UNCLASSIFIED", 1)
                .containsEntry("MEDIUM", 0).containsEntry("ADVANCED", 0);
    }

    @Test
    void activityBucketsFinishedAndStartedBooksByMonth() throws Exception {
        String token = reader();
        JsonNode d = body(get("/api/analytics/reading-activity?months=3").header("Authorization", token)).get("data");

        assertThat(d.get("months")).hasSize(3);
        JsonNode thisMonth = d.at("/months/2");
        assertThat(thisMonth.get("month").asText()).isEqualTo(YearMonth.now().toString());
        assertThat(thisMonth.get("finished").asInt()).isEqualTo(1);   // The Silmarillion
        assertThat(thisMonth.get("pages").asLong()).isEqualTo(365);
        assertThat(thisMonth.get("started").asInt()).isEqualTo(1);    // Orient Express
        assertThat(d.at("/months/0/finished").asInt()).isZero();
        assertThat(d.get("undatedRead").asInt()).isEqualTo(1);
    }

    @Test
    void statisticsArePrivateToEachReader() throws Exception {
        reader();
        String someoneElse = newUser();
        JsonNode d = body(get("/api/analytics/overview").header("Authorization", someoneElse)).get("data");
        assertThat(d.at("/shelves/total").asInt()).isZero();
        assertThat(d.at("/goal/pace").asText()).isEqualTo("NO_GOAL");
        assertThat(d.get("averageRatingGiven").isNull()).isTrue();
    }

    @Test
    void activityRejectsAnOutOfRangeWindow() throws Exception {
        String token = newUser();
        mvc.perform(get("/api/analytics/reading-activity?months=0").header("Authorization", token))
                .andExpect(status().isBadRequest());
    }

    @Test
    void analyticsNeedAuthentication() throws Exception {
        mvc.perform(get("/api/analytics/overview")).andExpect(status().isUnauthorized());
    }
}
