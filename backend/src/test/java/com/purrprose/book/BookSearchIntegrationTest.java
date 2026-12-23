package com.purrprose.book;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.preference.ReadingLevel;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookSearchIntegrationTest extends ApiTestSupport {

    String token;
    Book hobbit, silmarillion, hobbitCompanion, dune, rebecca;

    @BeforeEach
    void catalogue() throws Exception {
        token = newUser();
        Genre fantasy = genre("Fantasy", "fantasy");
        Genre sf = genre("Science Fiction", "science-fiction");
        Genre mystery = genre("Mystery", "mystery");
        Author tolkien = author("J.R.R. Tolkien");
        Author herbert = author("Frank Herbert");
        Author duMaurier = author("Daphne du Maurier");
        Author fan = author("Some Fan");

        hobbit = save(book("The Hobbit", tolkien, fantasy).withIsbn("054792822X", "9780547928227").withYear(1937)
                .withPages(310).withRating(new BigDecimal("4.30"), 900).withPopularity(0.9)
                .withLevel(ReadingLevel.MEDIUM, LevelSource.AUTOMATIC, new BigDecimal("0.700")));
        silmarillion = save(book("The Silmarillion", tolkien, fantasy).withYear(1977).withPages(480)
                .withRating(new BigDecimal("3.90"), 300).withPopularity(0.6)
                .withLevel(ReadingLevel.ADVANCED, LevelSource.MANUAL, BigDecimal.ONE));
        hobbitCompanion = save(book("A Reader's Guide to the Hobbit", fan, fantasy).withYear(2001).withPages(120)
                .withPopularity(0.95));
        dune = save(book("Dune", herbert, sf).withYear(1965).withPages(600).withRating(new BigDecimal("4.25"), 700)
                .withPopularity(0.85).withLevel(ReadingLevel.ADVANCED, LevelSource.AUTOMATIC, new BigDecimal("0.600")));
        rebecca = save(book("Rebecca", duMaurier, mystery).withYear(1938).withPages(380)
                .withRating(new BigDecimal("4.10"), 400).withPopularity(0.5));
    }

    private List<String> titles(String url) throws Exception {
        JsonNode res = body(get(url).header("Authorization", token));
        List<String> out = new ArrayList<>();
        res.at("/data/items").forEach(n -> out.add(n.get("title").asText()));
        return out;
    }

    @Test
    void relevanceRanksExactTitleAboveMorePopularPartialMatch() throws Exception {
        // The companion guide is more popular, but "The Hobbit" is an exact title match.
        assertThat(titles("/api/books/search?q=the hobbit")).containsExactly("The Hobbit", "A Reader's Guide to the Hobbit");
    }

    @Test
    void searchByAuthorIsAccentAndPunctuationInsensitive() throws Exception {
        assertThat(titles("/api/books/search?q=j r r tolkien&searchIn=AUTHOR"))
                .containsExactlyInAnyOrder("The Hobbit", "The Silmarillion");
        assertThat(titles("/api/books/search?q=du maurier")).containsExactly("Rebecca");
    }

    @Test
    void tokensCanMixAuthorAndTitle() throws Exception {
        assertThat(titles("/api/books/search?q=tolkien hobbit")).containsExactly("The Hobbit");
    }

    @Test
    void isbnSearchAcceptsHyphensAndEitherForm() throws Exception {
        assertThat(titles("/api/books/search?q=978-0-547-92822-7")).containsExactly("The Hobbit");
        assertThat(titles("/api/books/search?q=0-547-92822-X&searchIn=ISBN")).containsExactly("The Hobbit");
        assertThat(titles("/api/books/search?q=9780000000002&searchIn=ISBN")).isEmpty();
    }

    @Test
    void filtersCombine() throws Exception {
        assertThat(titles("/api/books?genre=fantasy&level=ADVANCED")).containsExactly("The Silmarillion");
        assertThat(titles("/api/books?yearFrom=1930&yearTo=1940&sort=NEWEST")).containsExactly("Rebecca", "The Hobbit");
        assertThat(titles("/api/books?minRating=4.2&sort=RATING")).containsExactly("The Hobbit", "Dune");
        assertThat(titles("/api/books?length=SHORT")).containsExactly("A Reader's Guide to the Hobbit");
        assertThat(titles("/api/books?length=LONG&sort=TITLE")).containsExactly("Dune", "The Silmarillion");
        assertThat(titles("/api/books?genre=mystery&genre=science-fiction")).containsExactly("Dune", "Rebecca");
    }

    @Test
    void readStatusFilterUsesTheCallersOwnLibrary() throws Exception {
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + dune.getId() + ",\"status\":\"READ\"}")).andExpect(status().isCreated());

        assertThat(titles("/api/books?readStatus=READ")).containsExactly("Dune");
        assertThat(titles("/api/books?readStatus=UNREAD")).doesNotContain("Dune").hasSize(4);
        // Another reader's library is independent.
        String other = token;
        token = newUser();
        assertThat(titles("/api/books?readStatus=READ")).isEmpty();
        token = other;
    }

    @Test
    void resultsCarryTheCallersShelfStatus() throws Exception {
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"bookId\":" + hobbit.getId() + ",\"status\":\"CURRENTLY_READING\",\"progressPercent\":40}"));
        JsonNode items = body(get("/api/books/search?q=hobbit").header("Authorization", token)).at("/data/items");
        assertThat(items.get(0).at("/shelf/status").asText()).isEqualTo("CURRENTLY_READING");
        assertThat(items.get(0).at("/shelf/progressPercent").asInt()).isEqualTo(40);
        assertThat(items.get(1).get("shelf").isNull()).isTrue();
    }

    @Test
    void paginationReportsTotals() throws Exception {
        JsonNode data = body(get("/api/books?size=2&page=1").header("Authorization", token)).get("data");
        assertThat(data.get("totalItems").asInt()).isEqualTo(5);
        assertThat(data.get("totalPages").asInt()).isEqualTo(3);
        assertThat(data.get("items")).hasSize(2);
    }

    @Test
    void invalidParametersAreRejected() throws Exception {
        mvc.perform(get("/api/books/search").header("Authorization", token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("QUERY_REQUIRED"));
        mvc.perform(get("/api/books?size=500").header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books?level=GENIUS").header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/books")).andExpect(status().isUnauthorized());
    }

    @Test
    void wildcardsInQueriesAreLiteral() throws Exception {
        assertThat(titles("/api/books/search?q=%25")).isEmpty();
        assertThat(titles("/api/books/search?q=_")).isEmpty();
    }

    @Test
    void detailIncludesMoreByTheSameAuthorAndLevelInfo() throws Exception {
        mvc.perform(get("/api/books/" + hobbit.getId()).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isbn13").value("9780547928227"))
                .andExpect(jsonPath("$.data.readingLevel.level").value("MEDIUM"))
                .andExpect(jsonPath("$.data.readingLevel.source").value("AUTOMATIC"))
                .andExpect(jsonPath("$.data.moreByAuthors[0].title").value("The Silmarillion"))
                .andExpect(jsonPath("$.data.libraryEntry").doesNotExist());
        mvc.perform(get("/api/books/999999").header("Authorization", token)).andExpect(status().isNotFound());
    }

    @Test
    void genresAndAuthorAutocomplete() throws Exception {
        mvc.perform(get("/api/genres").header("Authorization", token))
                .andExpect(jsonPath("$.data[0].slug").value("fantasy"))
                .andExpect(jsonPath("$.data.length()").value(3));
        mvc.perform(get("/api/authors?q=Tolk").header("Authorization", token))
                .andExpect(jsonPath("$.data[0].name").value("J.R.R. Tolkien"))
                .andExpect(jsonPath("$.data[0].bookCount").value(2));
        mvc.perform(get("/api/authors?q=maurier").header("Authorization", token))
                .andExpect(jsonPath("$.data[0].name").value("Daphne du Maurier"));
    }
}
