package com.purrprose.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.purrprose.preference.UserPreferencesRepository;
import com.purrprose.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end auth flow through the real security filter chain, controllers and JPA. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired UserPreferencesRepository preferences;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @BeforeEach
    void clean() {
        // Rows other test classes leave behind that reference users (the test context is shared).
        jdbc.update("delete from book_level_predictions");
        jdbc.update("delete from user_books");
        preferences.deleteAll();
        users.deleteAll();
    }

    private MvcResult register(String email, String password, String name) throws Exception {
        String body = json.writeValueAsString(new java.util.LinkedHashMap<>(java.util.Map.of(
                "email", email, "password", password, "displayName", name)));
        return mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    private String tokenOf(MvcResult result) throws Exception {
        JsonNode root = json.readTree(result.getResponse().getContentAsString());
        return root.at("/data/token").asText();
    }

    @Test
    void registerCreatesUserWithHashedPasswordAndEmptyPreferences() throws Exception {
        MvcResult res = register("  Reader@Example.com ", "whiskers123", "Reader");

        assertThat(res.getResponse().getStatus()).isEqualTo(201);
        JsonNode data = json.readTree(res.getResponse().getContentAsString()).get("data");
        assertThat(data.get("token").asText()).isNotBlank();
        assertThat(data.at("/user/email").asText()).isEqualTo("reader@example.com");
        assertThat(data.at("/user/onboardingCompleted").asBoolean()).isFalse();
        assertThat(data.at("/user/passwordHash").isMissingNode()).isTrue();

        var saved = users.findByEmailIgnoreCase("reader@example.com").orElseThrow();
        assertThat(saved.getPasswordHash()).startsWith("$2").isNotEqualTo("whiskers123");
        assertThat(preferences.findByUserId(saved.getId())).isPresent();
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        register("dup@example.com", "whiskers123", "One");
        MvcResult second = register("DUP@example.com", "whiskers123", "Two");
        assertThat(second.getResponse().getStatus()).isEqualTo(409);
        assertThat(second.getResponse().getContentAsString()).contains("EMAIL_TAKEN");
    }

    @Test
    void weakPasswordAndBadEmailFailValidationWithFieldErrors() throws Exception {
        MvcResult res = register("not-an-email", "short", "X");
        assertThat(res.getResponse().getStatus()).isEqualTo(400);
        JsonNode err = json.readTree(res.getResponse().getContentAsString()).get("error");
        assertThat(err.get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(err.get("fieldErrors").findValuesAsText("field")).contains("email", "password");
    }

    @Test
    void loginSucceedsWithCorrectPasswordAndFailsOtherwise() throws Exception {
        register("login@example.com", "whiskers123", "Login");

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"LOGIN@example.com\",\"password\":\"whiskers123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"login@example.com\",\"password\":\"wrong-pass1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));

        // Unknown email gives the same response: no account enumeration.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"whiskers123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void protectedRoutesRequireAValidToken() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHENTICATED"));

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer garbage"))
                .andExpect(status().isUnauthorized());

        String token = tokenOf(register("me@example.com", "whiskers123", "Me"));
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("me@example.com"));
    }

    @Test
    void regularUsersCannotReachAdminRoutes() throws Exception {
        String token = tokenOf(register("user@example.com", "whiskers123", "User"));
        mvc.perform(post("/api/admin/books/1/classify").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    void profileUpdateAndPasswordChange() throws Exception {
        String token = tokenOf(register("prof@example.com", "whiskers123", "Old Name"));

        mvc.perform(patch("/api/users/me").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"New Name\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("New Name"));

        mvc.perform(put("/api/users/me/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-pass1\",\"newPassword\":\"newpurr456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("WRONG_PASSWORD"));

        mvc.perform(put("/api/users/me/password").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"whiskers123\",\"newPassword\":\"newpurr456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.token").isNotEmpty());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"prof@example.com\",\"password\":\"newpurr456\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void passwordChangeSignsOutOtherSessionsButKeepsTheNewOne() throws Exception {
        String laptop = tokenOf(register("revoke@example.com", "whiskers123", "Reader"));
        String phone = tokenOf(login("revoke@example.com", "whiskers123"));

        MvcResult changed = mvc.perform(put("/api/users/me/password").header("Authorization", "Bearer " + laptop)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"whiskers123\",\"newPassword\":\"newpurr456\"}"))
                .andExpect(status().isOk()).andReturn();
        String fresh = tokenOf(changed);

        // Both old tokens are revoked at once, even though they have not expired.
        for (String old : new String[]{laptop, phone}) {
            mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + old))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + fresh))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("revoke@example.com"));
    }

    @Test
    void repeatedWrongPasswordsLockTheAccountForThisAddressEvenWithTheRightOne() throws Exception {
        register("brute@example.com", "whiskers123", "Reader");
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"brute@example.com\",\"password\":\"guess" + i + "abc\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"BRUTE@example.com\",\"password\":\"whiskers123\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value("TOO_MANY_ATTEMPTS"));
        // Other accounts are unaffected.
        register("bystander@example.com", "whiskers123", "Reader");
        login("bystander@example.com", "whiskers123");
    }

    @Test
    void aSuccessfulLoginClearsEarlierFailures() throws Exception {
        register("forgetful@example.com", "whiskers123", "Reader");
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"email\":\"forgetful@example.com\",\"password\":\"oops" + i + "abc\"}"))
                        .andExpect(status().isUnauthorized());
            }
            login("forgetful@example.com", "whiskers123");   // 4 + 4 failures, but never 5 in a row
        }
    }

    private MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk()).andReturn();
    }
}
