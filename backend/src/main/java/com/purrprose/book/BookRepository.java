package com.purrprose.book;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface BookRepository extends JpaRepository<Book, Long> {

    @Query("""
            select distinct b from Book b join b.authors a
            where a in :authors and b.id <> :excludeId
            order by b.popularityScore desc
            """)
    List<Book> findByAnyAuthor(@Param("authors") Collection<Author> authors,
                               @Param("excludeId") Long excludeId,
                               Pageable pageable);

    List<Book> findByIdIn(Collection<Long> ids);

    @Query("select b.id from Book b order by b.id")
    List<Long> findAllIds();
}
