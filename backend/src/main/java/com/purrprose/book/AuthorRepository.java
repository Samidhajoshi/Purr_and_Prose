package com.purrprose.book;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AuthorRepository extends JpaRepository<Author, Long> {

    Optional<Author> findByNormalizedName(String normalizedName);

    List<Author> findByIdIn(Collection<Long> ids);

    /**
     * Autocomplete: authors whose normalised name starts with, or has a word starting with, the query.
     * Authors with more books in the catalogue come first.
     */
    @Query("""
            select a, (select count(b) from Book b join b.authors ba where ba = a) as bookCount
            from Author a
            where a.normalizedName like concat(:q, '%') or a.normalizedName like concat('% ', :q, '%')
            order by bookCount desc, a.name asc
            """)
    List<Object[]> searchWithBookCounts(@Param("q") String normalizedQuery, Pageable pageable);
}
