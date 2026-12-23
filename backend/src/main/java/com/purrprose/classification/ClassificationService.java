package com.purrprose.classification;

import com.purrprose.book.Book;
import com.purrprose.book.BookRepository;
import com.purrprose.book.LevelSource;
import com.purrprose.book.dto.BookDtos.LevelInfo;
import com.purrprose.classification.dto.ClassificationDtos.ClassifyAllResult;
import com.purrprose.classification.dto.ClassificationDtos.PredictionDto;
import com.purrprose.common.exception.ApiException;
import com.purrprose.ml.MlClient;
import com.purrprose.ml.MlDtos.Classification;
import com.purrprose.preference.ReadingLevel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

/**
 * Reading-level decisions. The one rule that matters: a MANUAL level always wins. Automatic predictions are
 * still recorded for a manually-levelled book (useful for auditing the classifier), but never applied to it.
 */
@Service
public class ClassificationService {

    private static final Logger log = LoggerFactory.getLogger(ClassificationService.class);

    private final MlClient ml;
    private final BookRepository books;
    private final BookLevelPredictionRepository predictions;
    private final TransactionTemplate tx;

    public ClassificationService(MlClient ml, BookRepository books, BookLevelPredictionRepository predictions,
                                 TransactionTemplate tx) {
        this.ml = ml;
        this.books = books;
        this.predictions = predictions;
        this.tx = tx;
    }

    /** Runs the automatic classifier for one book and records the result. */
    public PredictionDto classifyAutomatically(Long bookId) {
        requireBook(bookId);
        Classification c = ml.classify(bookId).orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                "NO_USABLE_TEXT", "There is not enough text about this book to estimate its reading level."));
        PredictionDto dto = tx.execute(status -> record(bookId, c));
        ml.rebuildIndexQuietly();
        return dto;
    }

    @Transactional
    public PredictionDto setManualLevel(Long bookId, ReadingLevel level, Long adminId) {
        Book book = requireBook(bookId);
        BookLevelPrediction p = predictions.save(BookLevelPrediction.manual(book, level, adminId));
        book.withLevel(level, LevelSource.MANUAL, p.getConfidence());
        afterCommit();
        return PredictionDto.from(p, true, LevelInfo.from(book));
    }

    /** Removes the manual override: the latest automatic prediction (if any) becomes effective again. */
    @Transactional
    public LevelInfo clearManualLevel(Long bookId) {
        Book book = requireBook(bookId);
        if (book.getReadingLevelSource() != LevelSource.MANUAL) {
            throw ApiException.badRequest("NO_MANUAL_LEVEL", "This book has no manual reading level to remove.");
        }
        Optional<BookLevelPrediction> latest =
                predictions.findFirstByBookIdAndMethodOrderByCreatedAtDescIdDesc(bookId, LevelSource.AUTOMATIC);
        if (latest.isPresent()) {
            book.withLevel(latest.get().getPredictedLevel(), LevelSource.AUTOMATIC, latest.get().getConfidence());
        } else {
            book.withLevel(null, null, null);
        }
        afterCommit();
        return LevelInfo.from(book);
    }

    @Transactional(readOnly = true)
    public List<PredictionDto> history(Long bookId) {
        Book book = requireBook(bookId);
        return predictions.findByBookIdOrderByCreatedAtDescIdDesc(bookId).stream()
                .map(p -> PredictionDto.from(p, false, LevelInfo.from(book))).toList();
    }

    /**
     * Classifies the whole catalogue, one short transaction per book so a failure does not undo the rest.
     * With onlyUnclassified, books that already have a level are skipped.
     */
    public ClassifyAllResult classifyAll(boolean onlyUnclassified) {
        int classified = 0, noText = 0, keptManual = 0, failed = 0;
        for (Long id : books.findAllIds()) {
            Book book = books.findById(id).orElse(null);
            if (book == null || (onlyUnclassified && book.getReadingLevel() != null)) {
                continue;
            }
            try {
                Optional<Classification> c = ml.classify(id);
                if (c.isEmpty()) {
                    noText++;
                    continue;
                }
                PredictionDto dto = tx.execute(status -> record(id, c.get()));
                if (dto != null && !dto.applied()) {
                    keptManual++;
                }
                classified++;
            } catch (ApiException e) {
                if (e.getStatus() == HttpStatus.SERVICE_UNAVAILABLE) {
                    throw e; // the engine is down: stop instead of failing a thousand times
                }
                failed++;
                log.warn("Classification failed for book {}: {}", id, e.getMessage());
            }
        }
        ml.rebuildIndexQuietly();
        return new ClassifyAllResult(classified, noText, keptManual, failed);
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private PredictionDto record(Long bookId, Classification c) {
        Book book = requireBook(bookId);
        ReadingLevel level = ReadingLevel.valueOf(c.level());
        BigDecimal confidence = BigDecimal.valueOf(c.confidence()).setScale(3, RoundingMode.HALF_UP);
        BookLevelPrediction p = predictions.save(BookLevelPrediction.automatic(book, level, confidence,
                c.modelVersion(), c.textSource(), c.sampleWordCount(), c.features(),
                BigDecimal.valueOf(c.fleschReadingEase()).setScale(2, RoundingMode.HALF_UP)));
        boolean applied = book.getReadingLevelSource() != LevelSource.MANUAL;
        if (applied) {
            book.withLevel(level, LevelSource.AUTOMATIC, confidence);
        }
        return PredictionDto.from(p, applied, LevelInfo.from(book), c.notes());
    }

    private void afterCommit() {
        // the ML service re-reads levels from the database, so tell it only once the change is committed
        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        ml.rebuildIndexQuietly();
                    }
                });
    }

    private Book requireBook(Long bookId) {
        return books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book"));
    }
}
