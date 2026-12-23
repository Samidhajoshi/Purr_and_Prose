package com.purrprose.book;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface GenreRepository extends JpaRepository<Genre, Long> {

    List<Genre> findAllByOrderByNameAsc();

    Optional<Genre> findBySlug(String slug);

    List<Genre> findByIdIn(Collection<Long> ids);
}
