package com.purrprose.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.purrprose.book.Author;
import com.purrprose.book.AuthorRepository;
import com.purrprose.book.Book;
import com.purrprose.book.BookRepository;
import com.purrprose.book.Genre;
import com.purrprose.book.GenreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Arrays;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Base for API tests: clean database per test, helpers to register users and create catalogue rows. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class ApiTestSupport {

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected BookRepository books;
    @Autowired protected AuthorRepository authors;
    @Autowired protected GenreRepository genres;

    private int userCounter;

    @BeforeEach
    void cleanDatabase() {
        for (String table : new String[]{"book_level_predictions", "user_books", "user_preferred_genres", "user_preferred_authors",
                "user_preferences", "book_genres", "book_authors", "books", "authors",
                "genres", "users"}) {
            jdbc.update("delete from " + table);
        }
    }

    /** Registers a fresh user and returns "Bearer &lt;token&gt;". */
    protected String newUser() throws Exception {
        String email = "reader" + (++userCounter) + "-" + System.nanoTime() + "@example.com";
        MvcResult res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", "whiskers123", "displayName", "Reader"))))
                .andReturn();
        return "Bearer " + json.readTree(res.getResponse().getContentAsString()).at("/data/token").asText();
    }

    protected Genre genre(String name, String slug) {
        return genres.save(new Genre(name, slug));
    }

    protected Author author(String name) {
        return authors.findByNormalizedName(com.purrprose.book.TextNormalizer.author(name))
                .orElseGet(() -> authors.save(new Author(name)));
    }

    protected Book book(String title, Author author, Genre... gs) {
        Book b = new Book(title).withDescription("A story called " + title + ".");
        b.getAuthors().add(author);
        b.getGenres().addAll(Arrays.asList(gs));
        return b;
    }

    protected Book save(Book b) {
        return books.save(b);
    }

    protected JsonNode body(MockHttpServletRequestBuilder request) throws Exception {
        return json.readTree(mvc.perform(request).andReturn().getResponse().getContentAsString());
    }
}
