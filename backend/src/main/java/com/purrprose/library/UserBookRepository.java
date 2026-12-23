package com.purrprose.library;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
