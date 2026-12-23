package com.purrprose.recommendation;

import com.purrprose.common.ApiResponse;
import com.purrprose.recommendation.dto.RecommendationDtos.BecauseYouRead;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendationFeed;
import com.purrprose.recommendation.dto.RecommendationDtos.RecommendedBook;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recommendations")
@Validated
public class RecommendationController {

    private final RecommendationService recommendations;

    public RecommendationController(RecommendationService recommendations) {
        this.recommendations = recommendations;
    }

    /** Personalised feed. Books already READ are left out unless includeRead=true. */
    @GetMapping
    public ApiResponse<RecommendationFeed> feed(@RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit,
                                                @RequestParam(defaultValue = "false") boolean includeRead,
                                                @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(recommendations.forUser(user.id(), limit, includeRead));
    }

    @GetMapping("/similar/{bookId}")
    public ApiResponse<List<RecommendedBook>> similar(@PathVariable Long bookId,
                                                      @RequestParam(defaultValue = "8") @Min(1) @Max(30) int limit,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(recommendations.similar(bookId, user.id(), limit));
    }

    /** Recommendation explanation for the book details page. */
    @GetMapping("/explain/{bookId}")
    public ApiResponse<RecommendedBook> explain(@PathVariable Long bookId, @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(recommendations.explain(bookId, user.id()));
    }

    @GetMapping("/because-you-read")
    public ApiResponse<BecauseYouRead> becauseYouRead(@RequestParam(defaultValue = "8") @Min(1) @Max(30) int limit,
                                                      @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(recommendations.becauseYouRead(user.id(), limit));
    }
}
