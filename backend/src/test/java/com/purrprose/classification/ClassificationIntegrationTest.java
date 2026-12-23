package com.purrprose.classification;

import com.fasterxml.jackson.databind.JsonNode;
import com.purrprose.book.Book;
import com.purrprose.book.LevelSource;
import com.purrprose.ml.MlClient;
import com.purrprose.ml.MlDtos;
import com.purrprose.support.ApiTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ClassificationIntegrationTest extends ApiTestSupport {

    @MockitoBean
    MlClient ml;

    Book book;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        book = save(book("Treasure Island", author("Robert Louis Stevenson"), genre("Adventure", "adventure")));
        admin = newUser();
        Long adminId = body(get("/api/users/me").header("Authorization", admin)).at("/data/id").asLong();
        jdbc.update("update users set role = 'ADMIN' where id = ?", adminId);
    }

    private static Optional<MlDtos.Classification> predicted(String level, double confidence) {
        return Optional.of(new MlDtos.Classification(1L, level, confidence, "AUTOMATIC", "flesch-bands-1.0",
                "FULL_TEXT_EXTRACT", 4800, 72.4, Map.of("avg_sentence_length", 14.2, "windows", 6), List.of()));
    }

    private JsonNode classify(String bodyJson) throws Exception {
        return body(post("/api/admin/books/" + book.getId() + "/classify").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content(bodyJson));
    }

    @Test
    void regularUsersCannotClassify() throws Exception {
        mvc.perform(post("/api/admin/books/" + book.getId() + "/classify").header("Authorization", newUser())
                .contentType(MediaType.APPLICATION_JSON).content("{\"level\":\"MEDIUM\"}")).andExpect(status().isForbidden());
    }

    @Test
    void automaticPredictionIsStoredWithItsEvidenceAndApplied() throws Exception {
        when(ml.classify(anyLong())).thenReturn(predicted("BEGINNER", 0.82));
        JsonNode res = classify("{}").get("data");
        assertThat(res.get("applied").asBoolean()).isTrue();
        assertThat(res.get("method").asText()).isEqualTo("AUTOMATIC");
        assertThat(res.get("modelVersion").asText()).isEqualTo("flesch-bands-1.0");
        assertThat(res.at("/features/avg_sentence_length").asDouble()).isEqualTo(14.2);

        Book after = books.findById(book.getId()).orElseThrow();
        assertThat(after.getReadingLevel().name()).isEqualTo("BEGINNER");
        assertThat(after.getReadingLevelSource()).isEqualTo(LevelSource.AUTOMATIC);
        assertThat(after.getReadingLevelConfidence()).isEqualByComparingTo("0.820");
    }

    @Test
    void manualLevelOverridesAndLaterAutomaticRunsDoNotReplaceIt() throws Exception {
        assertThat(classify("{\"level\":\"ADVANCED\"}").at("/data/method").asText()).isEqualTo("MANUAL");

        when(ml.classify(anyLong())).thenReturn(predicted("BEGINNER", 0.9));
        JsonNode auto = classify("{}").get("data");
        assertThat(auto.get("applied").asBoolean()).isFalse(); // recorded for audit, not applied
        assertThat(auto.at("/effective/level").asText()).isEqualTo("ADVANCED");
        assertThat(books.findById(book.getId()).orElseThrow().getReadingLevelSource()).isEqualTo(LevelSource.MANUAL);

        mvc.perform(get("/api/admin/books/" + book.getId() + "/level-history").header("Authorization", admin))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].method").value("AUTOMATIC"))
                .andExpect(jsonPath("$.data[1].method").value("MANUAL"));
    }

    @Test
    void clearingTheManualLevelFallsBackToTheLatestAutomaticPrediction() throws Exception {
        when(ml.classify(anyLong())).thenReturn(predicted("MEDIUM", 0.6));
        classify("{}");
        classify("{\"level\":\"ADVANCED\"}");
        mvc.perform(delete("/api/admin/books/" + book.getId() + "/manual-level").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.level").value("MEDIUM"))
                .andExpect(jsonPath("$.data.source").value("AUTOMATIC"));
        mvc.perform(delete("/api/admin/books/" + book.getId() + "/manual-level").header("Authorization", admin))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bookWithoutUsableTextStaysUnclassified() throws Exception {
        when(ml.classify(anyLong())).thenReturn(Optional.empty());
        mvc.perform(post("/api/admin/books/" + book.getId() + "/classify").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("NO_USABLE_TEXT"));
        assertThat(books.findById(book.getId()).orElseThrow().getReadingLevel()).isNull();
    }

    @Test
    void classifyAllCountsOutcomes() throws Exception {
        Book other = save(book("Notes", author("Somebody"), genre("Other", "other")));
        when(ml.classify(book.getId())).thenReturn(predicted("BEGINNER", 0.8));
        when(ml.classify(other.getId())).thenReturn(Optional.empty());
        mvc.perform(post("/api/admin/books/classify-all").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classified").value(1))
                .andExpect(jsonPath("$.data.noUsableText").value(1));
    }
}
