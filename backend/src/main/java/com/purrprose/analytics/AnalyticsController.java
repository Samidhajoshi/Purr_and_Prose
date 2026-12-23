package com.purrprose.analytics;

import com.purrprose.analytics.dto.AnalyticsDtos.Activity;
import com.purrprose.analytics.dto.AnalyticsDtos.Overview;
import com.purrprose.analytics.dto.AnalyticsDtos.Taste;
import com.purrprose.common.ApiResponse;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The caller's own reading statistics. */
@RestController
@RequestMapping("/api/analytics")
@Validated
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/overview")
    public ApiResponse<Overview> overview(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(analytics.overview(user.id()));
    }

    /** Favourite genres, authors and reading-level mix, from books marked READ. */
    @GetMapping("/genres")
    public ApiResponse<Taste> genres(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(analytics.taste(user.id()));
    }

    @GetMapping("/reading-activity")
    public ApiResponse<Activity> activity(@RequestParam(defaultValue = "12") @Min(1) @Max(36) int months,
                                          @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(analytics.activity(user.id(), months));
    }
}
