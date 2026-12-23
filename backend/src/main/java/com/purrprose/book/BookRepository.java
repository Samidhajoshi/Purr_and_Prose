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

    /** Catalogue popularity order. {@code exclude} must not be empty (pass a sentinel such as -1). */
    @Query("select b from Book b where b.id not in :exclude order by b.popularityScore desc, b.id asc")
    List<Book> findPopular(@Param("exclude") Collection<Long> exclude, Pageable pageable);

    @Query("""
            select distinct b from Book b join b.genres g
            where g.id in :genreIds and b.id not in :exclude
            order by b.popularityScore desc, b.id asc
            """)
    List<Book> findPopularInGenres(@Param("genreIds") Collection<Long> genreIds,
                                   @Param("exclude") Collection<Long> exclude,
                                   Pageable pageable);

    /** (id, popularityScore, averageRating, ratingsCount) of every book with a community rating. */
    @Query("select b.id, b.popularityScore, b.averageRating, b.ratingsCount from Book b where b.averageRating is not null")
    List<Object[]> ratingStats();

    @Query("select b.popularityScore from Book b")
    List<Double> allPopularityScores();

    @Query("select distinct b.id from Book b join b.genres g where g.id in :genreIds")
    List<Long> findIdsInGenres(@Param("genreIds") Collection<Long> genreIds);
}
