package com.purrprose.library;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LibraryIntegrationTest extends ApiTestSupport {

    String token;
    Book dune, emma;

    @BeforeEach
    void setUp() throws Exception {
        token = newUser();
        Genre g = genre("Classics", "classics");
        dune = save(book("Dune", author("Frank Herbert"), g));
        emma = save(book("Emma", author("Jane Austen"), g));
    }

    private JsonNode add(Long bookId, String extra) throws Exception {
        return body(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + bookId + extra + "}"));
    }

    private org.springframework.test.web.servlet.ResultActions update(long entryId, String jsonBody) throws Exception {
        return mvc.perform(put("/api/library/" + entryId).header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content(jsonBody));
    }

    @Test
    void addingTheSameBookTwiceIsRejected() throws Exception {
        assertThat(add(dune.getId(), ",\"status\":\"WANT_TO_READ\"").at("/data/status").asText()).isEqualTo("WANT_TO_READ");
        JsonNode dup = add(dune.getId(), ",\"status\":\"READ\"");
        assertThat(dup.at("/error/code").asText()).isEqualTo("ALREADY_IN_LIBRARY");
        assertThat(jdbc.queryForObject("select count(*) from user_books", Integer.class)).isEqualTo(1);
    }

    @Test
    void ratingIsOnlyAllowedOnceRead() throws Exception {
        JsonNode res = add(dune.getId(), ",\"status\":\"WANT_TO_READ\",\"rating\":5");
        assertThat(res.at("/error/code").asText()).isEqualTo("RATING_REQUIRES_READ");
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + dune.getId() + ",\"status\":\"READ\",\"rating\":7}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.fieldErrors[0].field").value("rating"));
    }

    @Test
    void statusChangesFillSensibleDefaults() throws Exception {
        long id = add(dune.getId(), ",\"status\":\"WANT_TO_READ\"").at("/data/id").asLong();
        String today = LocalDate.now().toString();

        update(id, "{\"status\":\"CURRENTLY_READING\",\"progressPercent\":35}")
                .andExpect(jsonPath("$.data.startedAt").value(today))
                .andExpect(jsonPath("$.data.progressPercent").value(35));

        update(id, "{\"status\":\"READ\",\"rating\":4,\"startedAt\":\"" + today + "\",\"notes\":\"  Spice!  \"}")
                .andExpect(jsonPath("$.data.finishedAt").value(today))
                .andExpect(jsonPath("$.data.progressPercent").value(100))
                .andExpect(jsonPath("$.data.rating").value(4))
                .andExpect(jsonPath("$.data.notes").value("Spice!"));

        // Back to want-to-read: rating, dates and progress reset.
        update(id, "{\"status\":\"WANT_TO_READ\"}")
                .andExpect(jsonPath("$.data.rating").doesNotExist())
                .andExpect(jsonPath("$.data.startedAt").doesNotExist())
                .andExpect(jsonPath("$.data.progressPercent").value(0));
    }

    @Test
    void datesAreValidated() throws Exception {
        long id = add(dune.getId(), ",\"status\":\"READ\"").at("/data/id").asLong();
        String tomorrow = LocalDate.now().plusDays(1).toString();
        update(id, "{\"status\":\"READ\",\"finishedAt\":\"" + tomorrow + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("DATE_IN_FUTURE"));
        update(id, "{\"status\":\"READ\",\"startedAt\":\"2024-05-10\",\"finishedAt\":\"2024-05-01\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("DATES_OUT_OF_ORDER"));
    }

    @Test
    void usersCannotSeeOrChangeEachOthersEntries() throws Exception {
        long mine = add(dune.getId(), ",\"status\":\"READ\"").at("/data/id").asLong();
        String intruder = newUser();
        mvc.perform(put("/api/library/" + mine).header("Authorization", intruder).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"DROPPED\"}")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/library/" + mine).header("Authorization", intruder)).andExpect(status().isNotFound());
        mvc.perform(get("/api/library").header("Authorization", intruder))
                .andExpect(jsonPath("$.data.entries.totalItems").value(0));
        mvc.perform(get("/api/library").header("Authorization", token))
                .andExpect(jsonPath("$.data.entries.items[0].status").value("READ"));
    }

    @Test
    void listFiltersByShelfAndReportsCounts() throws Exception {
        add(dune.getId(), ",\"status\":\"READ\"");
        long emmaId = add(emma.getId(), ",\"status\":\"DROPPED\"").at("/data/id").asLong();

        mvc.perform(get("/api/library?status=DROPPED").header("Authorization", token))
                .andExpect(jsonPath("$.data.entries.items.length()").value(1))
                .andExpect(jsonPath("$.data.entries.items[0].book.title").value("Emma"))
                .andExpect(jsonPath("$.data.counts.READ").value(1))
                .andExpect(jsonPath("$.data.counts.DROPPED").value(1))
                .andExpect(jsonPath("$.data.counts.WANT_TO_READ").value(0));

        mvc.perform(delete("/api/library/" + emmaId).header("Authorization", token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/library").header("Authorization", token))
                .andExpect(jsonPath("$.data.counts.DROPPED").value(0));
    }

    @Test
    void addingAMissingBookIs404() throws Exception {
        assertThat(add(424242L, ",\"status\":\"READ\"").at("/error/code").asText()).isEqualTo("NOT_FOUND");
    }
}
