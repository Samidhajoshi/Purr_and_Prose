package com.purrprose.discovery;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DiscoveryIntegrationTest extends ApiTestSupport {

    Genre fantasy, mystery;
    Author someone;

    @BeforeEach
    void genres() {
        fantasy = genre("Fantasy", "fantasy");
        mystery = genre("Mystery", "mystery");
        someone = author("Some Author");
    }

    private Book book(String title, Genre g, double popularity, String rating, int ratings) {
        Book b = book(title, someone, g).withPopularity(popularity);
        if (rating != null) {
            b.withRating(new BigDecimal(rating), ratings);
        }
        return save(b);
    }

    private void shelve(String token, Book b, String status) throws Exception {
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("bookId", b.getId(), "status", status))))
                .andExpect(status().isCreated());
    }

    private static List<String> titles(JsonNode shelf) {
        List<String> out = new ArrayList<>();
        shelf.get("items").forEach(i -> out.add(i.get("title").asText()));
        return out;
    }

    @Test
    void trendingFallsBackToCataloguePopularityAndSaysSo() throws Exception {
        Book a = book("A", fantasy, 0.9, null, 0);
        book("B", fantasy, 0.5, null, 0);
        book("C", mystery, 0.7, null, 0);
        String token = newUser();
        shelve(token, a, "WANT_TO_READ");

        JsonNode d = body(get("/api/discover/trending").header("Authorization", token)).get("data");
        assertThat(d.get("source").asText()).isEqualTo("CATALOGUE");
        assertThat(titles(d)).containsExactly("C", "B"); // A is already on the shelf
    }

    @Test
    void trendingUsesRecentActivityByOtherReadersOnceThereIsEnough() throws Exception {
        List<Book> active = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            active.add(book("Active " + i, fantasy, 0.1, null, 0));
        }
        book("Popular but quiet", fantasy, 0.99, null, 0);
        String r1 = newUser();
        String r2 = newUser();
        for (Book b : active) {
            shelve(r1, b, "WANT_TO_READ");
            shelve(r2, b, "CURRENTLY_READING");
        }
        String viewer = newUser();
        shelve(viewer, active.get(0), "READ");

        JsonNode d = body(get("/api/discover/trending").header("Authorization", viewer)).get("data");
        assertThat(d.get("source").asText()).isEqualTo("COMMUNITY");
        assertThat(titles(d)).containsExactlyInAnyOrder("Active 1", "Active 2", "Active 3", "Active 4");
    }

    @Test
    void popularInFavouriteGenresNeedsFavouriteGenres() throws Exception {
        Book top = book("Top fantasy", fantasy, 0.9, null, 0);
        book("Second fantasy", fantasy, 0.8, null, 0);
        book("Third fantasy", fantasy, 0.3, null, 0);
        book("Mystery hit", mystery, 0.95, null, 0);
        String token = newUser();

        JsonNode none = body(get("/api/discover/favourite-genres").header("Authorization", token)).get("data");
        assertThat(none.get("items")).isEmpty();
        assertThat(none.get("note").asText()).isEqualTo("NO_FAVOURITE_GENRES");

        mvc.perform(put("/api/preferences").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"readingLevel\":\"MEDIUM\",\"genreIds\":[" + fantasy.getId() + "]}")).andExpect(status().isOk());
        shelve(token, top, "READ");
        JsonNode d = body(get("/api/discover/favourite-genres").header("Authorization", token)).get("data");
        assertThat(titles(d)).containsExactly("Second fantasy", "Third fantasy");
    }

    @Test
    void hiddenGemsAreWellRatedByEnoughPeopleButLittleKnown() throws Exception {
        // Popularity quantile 40% of {0.10, 0.20, 0.25, 0.80, 0.90} = 0.23; mean rating 4.24.
        book("Gem", fantasy, 0.10, "4.80", 50);                // qualifies
        book("Too few ratings", fantasy, 0.20, "5.00", 3);     // under the 10-rating minimum
        book("Middling", fantasy, 0.25, "3.00", 100);          // not obscure enough, and below the mean
        book("Famous", fantasy, 0.90, "4.90", 500);            // too popular to be hidden
        book("Popular and fine", mystery, 0.80, "3.50", 200);
        String token = newUser();

        JsonNode d = body(get("/api/discover/hidden-gems").header("Authorization", token)).get("data");
        assertThat(titles(d)).containsExactly("Gem");
    }

    @Test
    void hiddenGemsShowEachAuthorOnlyOnce() throws Exception {
        // Three well-rated sequels by one author outrank a standalone, but only the best sequel is shown.
        Author riordan = author("Rick Riordan");
        Author other = author("Another Writer");
        for (int i = 1; i <= 3; i++) {
            save(book("Sequel " + i, riordan, fantasy).withPopularity(0.10).withRating(new BigDecimal("4.9" + i), 80));
        }
        save(book("Standalone", other, fantasy).withPopularity(0.10).withRating(new BigDecimal("4.70"), 80));
        book("Famous 1", fantasy, 0.90, "3.90", 900);
        book("Famous 2", fantasy, 0.95, "3.80", 900);
        book("Famous 3", fantasy, 0.97, "3.70", 900);
        String token = newUser();

        JsonNode d = body(get("/api/discover/hidden-gems").header("Authorization", token)).get("data");
        assertThat(titles(d)).containsExactly("Sequel 3", "Standalone");
    }

    @Test
    void quantileMatchesNumpyLinearInterpolation() {
        assertThat(DiscoveryService.quantile(List.of(0.1, 0.2, 0.25, 0.8, 0.9), 0.4)).isCloseTo(0.23, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(DiscoveryService.quantile(List.of(), 0.4)).isZero();
    }
}
