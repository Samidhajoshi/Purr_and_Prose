package com.purrprose.book;

import com.purrprose.book.search.Isbn;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Mirrors ingestion/test_common.py so Java and Python normalise identically. */
class TextNormalizerTest {

    @Test
    void titles() {
        assertThat(TextNormalizer.title("The Hobbit: or, There and Back Again")).isEqualTo("hobbit or there and back again");
        assertThat(TextNormalizer.title("Les Misérables")).isEqualTo("les miserables");
        assertThat(TextNormalizer.title("Pride & Prejudice")).isEqualTo("pride and prejudice");
    }

    @Test
    void authors() {
        assertThat(TextNormalizer.author("J.R.R. Tolkien")).isEqualTo("jrr tolkien");
        assertThat(TextNormalizer.author("J. R. R. Tolkien")).isEqualTo("jrr tolkien");
        assertThat(TextNormalizer.author("Gabriel García Márquez")).isEqualTo("gabriel garcia marquez");
    }

    @Test
    void isbnVariants() {
        assertThat(Isbn.variants("0-547-92822-X")).containsExactly("054792822X", "9780547928227");
        assertThat(Isbn.variants("978-0-547-92822-7")).containsExactly("9780547928227", "054792822X");
        assertThat(Isbn.looksLikeIsbn("Dune")).isFalse();
        assertThat(Isbn.looksLikeIsbn("1984")).isFalse();
    }
}
