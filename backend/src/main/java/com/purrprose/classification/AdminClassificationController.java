package com.purrprose.classification;

import com.purrprose.book.dto.BookDtos.LevelInfo;
import com.purrprose.classification.dto.ClassificationDtos.ClassifyAllResult;
import com.purrprose.classification.dto.ClassificationDtos.ClassifyRequest;
import com.purrprose.classification.dto.ClassificationDtos.PredictionDto;
import com.purrprose.common.ApiResponse;
import com.purrprose.security.UserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admin-only (SecurityConfig restricts /api/admin/** to ROLE_ADMIN). */
@RestController
@RequestMapping("/api/admin/books")
public class AdminClassificationController {

    private final ClassificationService classification;

    public AdminClassificationController(ClassificationService classification) {
        this.classification = classification;
    }

    /** {"level":"MEDIUM"} sets a manual level; an empty body runs the automatic classifier. */
    @PostMapping("/{id}/classify")
    public ApiResponse<PredictionDto> classify(@PathVariable Long id,
                                               @RequestBody(required = false) ClassifyRequest body,
                                               @AuthenticationPrincipal UserPrincipal admin) {
        if (body != null && body.level() != null) {
            return ApiResponse.ok(classification.setManualLevel(id, body.level(), admin.id()));
        }
        return ApiResponse.ok(classification.classifyAutomatically(id));
    }

    @DeleteMapping("/{id}/manual-level")
    public ApiResponse<LevelInfo> clearManual(@PathVariable Long id) {
        return ApiResponse.ok(classification.clearManualLevel(id));
    }

    @GetMapping("/{id}/level-history")
    public ApiResponse<List<PredictionDto>> history(@PathVariable Long id) {
        return ApiResponse.ok(classification.history(id));
    }

    /** Classify the catalogue (synchronous; about a minute for ~1,000 books). */
    @PostMapping("/classify-all")
    public ApiResponse<ClassifyAllResult> classifyAll(@RequestParam(defaultValue = "true") boolean onlyUnclassified) {
        return ApiResponse.ok(classification.classifyAll(onlyUnclassified));
    }
}
