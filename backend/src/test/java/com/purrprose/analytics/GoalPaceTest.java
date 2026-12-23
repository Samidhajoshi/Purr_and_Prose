package com.purrprose.analytics;

import com.purrprose.analytics.dto.AnalyticsDtos.Goal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class GoalPaceTest {

    // 1 July 2026 is day 182 of 365, so a 24-book goal expects 24 * 182 / 365 = 11.97 books by then.
    private static final LocalDate MID_YEAR = LocalDate.of(2026, 7, 1);

    @Test
    void paceIsJudgedAgainstTheGoalProRatedToToday() {
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 11).pace()).isEqualTo("ON_TRACK");
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 12).pace()).isEqualTo("ON_TRACK");
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 13).pace()).isEqualTo("AHEAD");
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 10).pace()).isEqualTo("BEHIND");
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 24).pace()).isEqualTo("COMPLETE");
        assertThat(AnalyticsService.goal(MID_YEAR, 24, null, 11).expectedByNow()).isEqualTo(12.0);
    }

    @Test
    void earlyInTheYearNobodyIsBehind() {
        Goal g = AnalyticsService.goal(LocalDate.of(2026, 1, 3), 52, null, 0);
        assertThat(g.pace()).isEqualTo("ON_TRACK");
    }

    @Test
    void noGoalMeansNoPace() {
        assertThat(AnalyticsService.goal(MID_YEAR, null, "Read more", 5).pace()).isEqualTo("NO_GOAL");
        assertThat(AnalyticsService.goal(MID_YEAR, null, "Read more", 5).note()).isEqualTo("Read more");
    }
}
