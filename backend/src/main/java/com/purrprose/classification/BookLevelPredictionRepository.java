package com.purrprose.classification;

import com.purrprose.book.LevelSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BookLevelPredictionRepository extends JpaRepository<BookLevelPrediction, Long> {

    List<BookLevelPrediction> findByBookIdOrderByCreatedAtDescIdDesc(Long bookId);

    Optional<BookLevelPrediction> findFirstByBookIdAndMethodOrderByCreatedAtDescIdDesc(Long bookId, LevelSource method);
}
