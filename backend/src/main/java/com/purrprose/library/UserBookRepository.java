package com.purrprose.library;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserBookRepository extends JpaRepository<UserBook, Long> {

    @EntityGraph(attributePaths = "book")
    Page<UserBook> findByUserIdAndStatus(Long userId, ReadingStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "book")
    Page<UserBook> findByUserId(Long userId, Pageable pageable);

    Optional<UserBook> findByIdAndUserId(Long id, Long userId);

    Optional<UserBook> findByUserIdAndBookId(Long userId, Long bookId);

    boolean existsByUserIdAndBookId(Long userId, Long bookId);

    List<UserBook> findByUserIdAndBookIdIn(Long userId, Collection<Long> bookIds);

    @Query("select ub.status, count(ub) from UserBook ub where ub.user.id = :userId group by ub.status")
    List<Object[]> countByStatus(@Param("userId") Long userId);

    /** (bookId, status, rating) of every entry, oldest change first — the recommender's view of a library. */
    @Query("select ub.book.id, ub.status, ub.rating from UserBook ub where ub.user.id = :userId order by ub.updatedAt asc")
    List<Object[]> findInteractions(@Param("userId") Long userId);

    /** The whole library with each book's authors and genres — the input to reading analytics. */
    @EntityGraph(attributePaths = {"book", "book.authors", "book.genres"})
    List<UserBook> findAllByUserId(Long userId);

    @Query("select ub.book.id from UserBook ub where ub.user.id = :userId")
    List<Long> findBookIdsByUserId(@Param("userId") Long userId);

    /**
     * (bookId, distinct readers) for books that readers shelved or updated since {@code since}, excluding drops.
     * This is the only honest "trending" signal the app has: activity by its own readers.
     */
    @Query("""
            select ub.book.id, count(distinct ub.user.id) from UserBook ub
            where ub.updatedAt >= :since and ub.status <> com.purrprose.library.ReadingStatus.DROPPED
            group by ub.book.id
            having count(distinct ub.user.id) >= :minReaders
            order by count(distinct ub.user.id) desc, ub.book.id asc
            """)
    List<Object[]> recentActivity(@Param("since") Instant since, @Param("minReaders") long minReaders);
}
