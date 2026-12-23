package com.purrprose.recommendation;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.book.Author;
import com.purrprose.book.Book;
import com.purrprose.book.Genre;
import com.purrprose.common.exception.ApiException;
import com.purrprose.ml.MlClient;
import com.purrprose.ml.MlDtos;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The backend's half of the recommendation contract: what it sends to the engine and what it returns. */
class RecommendationIntegrationTest extends ApiTestSupport {

    @MockitoBean
    MlClient ml;

    Book hobbit, silmarillion, orient;
    Genre fantasy, mystery;

    @BeforeEach
    void catalogue() {
        fantasy = genre("Fantasy", "fantasy");
        mystery = genre("Mystery", "mystery");
        Author tolkien = author("J.R.R. Tolkien");
        hobbit = save(book("The Hobbit", tolkien, fantasy));
        silmarillion = save(book("The Silmarillion", tolkien, fantasy));
        orient = save(book("Murder on the Orient Express", author("Agatha Christie"), mystery));
    }

    private static MlDtos.Recommendation rec(Long id, String reason) {
        return new MlDtos.Recommendation(id, 0.8, Map.of("content", 1.0, "preference", 0.5, "history", 0.2, "level", 0.5),
                List.of(new MlDtos.Reason("content", reason, null)));
    }

    @Test
    void sendsPreferencesAndLibraryToTheEngineAndReturnsCardsInItsOrder() throws Exception {
        String token = newUser();
        mvc.perform(put("/api/preferences").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("readingLevel", "MEDIUM", "strictLevelFilter", true,
                        "preferredLength", "SHORT", "genreIds", List.of(fantasy.getId()),
                        "authorIds", List.of(hobbit.getAuthors().get(0).getId()))))).andExpect(status().isOk());
        mvc.perform(post("/api/library").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("bookId", hobbit.getId(), "status", "READ", "rating", 5))))
                .andExpect(status().isCreated());

        when(ml.recommend(any())).thenReturn(new MlDtos.RecommendResponse(
                List.of(rec(orient.getId(), "Popular with readers right now."),
                        rec(999_999L, "a book deleted since the index was built"),
                        rec(silmarillion.getId(), "Recommended because you enjoyed The Hobbit.")),
                Map.of("content", 0.3, "preference", 0.25, "history", 0.35, "level", 0.1)));

        JsonNode data = body(get("/api/recommendations?limit=5").header("Authorization", token)).get("data");

        ArgumentCaptor<MlDtos.RecommendRequest> sent = ArgumentCaptor.forClass(MlDtos.RecommendRequest.class);
        verify(ml).recommend(sent.capture());
        MlDtos.RecommendRequest req = sent.getValue();
        assertThat(req.limit()).isEqualTo(5);
        assertThat(req.includeRead()).isFalse();
        assertThat(req.strictLevel()).isTrue();
        assertThat(req.user().readingLevel()).isEqualTo("MEDIUM");
        assertThat(req.user().preferredLength()).isEqualTo("SHORT");
        assertThat(req.user().favouriteGenres()).containsExactly("fantasy");
        assertThat(req.user().favouriteAuthors()).containsExactly("jrr tolkien");
        assertThat(req.user().interactions()).containsExactly(new MlDtos.Interaction(hobbit.getId(), "READ", 5));

        assertThat(data.get("items")).hasSize(2); // the unknown id is dropped, order kept
        assertThat(data.at("/items/0/book/title").asText()).isEqualTo("Murder on the Orient Express");
        assertThat(data.at("/items/1/reasons/0/text").asText()).isEqualTo("Recommended because you enjoyed The Hobbit.");
        assertThat(data.at("/items/1/signals/content").asDouble()).isEqualTo(1.0);
        assertThat(data.at("/weights/history").asDouble()).isEqualTo(0.35);
        assertThat(data.get("strictLevel").asBoolean()).isTrue();
    }

    @Test
    void newUserWithoutPreferencesStillGetsAFeed() throws Exception {
        String token = newUser();
        when(ml.recommend(any())).thenReturn(new MlDtos.RecommendResponse(List.of(rec(hobbit.getId(), "Popular with readers right now.")), Map.of()));
        mvc.perform(get("/api/recommendations?includeRead=true").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].book.id").value(hobbit.getId()));
        ArgumentCaptor<MlDtos.RecommendRequest> sent = ArgumentCaptor.forClass(MlDtos.RecommendRequest.class);
        verify(ml).recommend(sent.capture());
        assertThat(sent.getValue().includeRead()).isTrue();
        assertThat(sent.getValue().user().interactions()).isEmpty();
    }

    @Test
    void engineOutageIsA503WithAFriendlyMessage() throws Exception {
        String token = newUser();
        when(ml.recommend(any())).thenThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "RECOMMENDER_UNAVAILABLE",
                "Our recommendation cat is napping. Please try again in a moment."));
        mvc.perform(get("/api/recommendations").header("Authorization", token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RECOMMENDER_UNAVAILABLE"));
    }

    @Test
    void similarAndExplainCheckTheBookExistsBeforeCallingTheEngine() throws Exception {
        String token = newUser();
        mvc.perform(get("/api/recommendations/similar/424242").header("Authorization", token)).andExpect(status().isNotFound());
        mvc.perform(get("/api/recommendations/explain/424242").header("Authorization", token)).andExpect(status().isNotFound());
        verify(ml, never()).similar(any());
        verify(ml, never()).explain(any());

        when(ml.similar(any())).thenReturn(List.of(rec(silmarillion.getId(), "Shares Fantasy with The Hobbit.")));
        mvc.perform(get("/api/recommendations/similar/" + hobbit.getId()).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].book.title").value("The Silmarillion"))
                .andExpect(jsonPath("$.data[0].reasons[0].text").value("Shares Fantasy with The Hobbit."));
    }

    @Test
    void limitIsValidated() throws Exception {
        mvc.perform(get("/api/recommendations?limit=500").header("Authorization", newUser())).andExpect(status().isBadRequest());
    }

    @Test
    void requiresLogin() throws Exception {
        mvc.perform(get("/api/recommendations")).andExpect(status().isUnauthorized());
    }
}
