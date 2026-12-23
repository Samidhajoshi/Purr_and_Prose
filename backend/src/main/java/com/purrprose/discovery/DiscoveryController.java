package com.purrprose.discovery;

import com.purrprose.common.ApiResponse;
import com.purrprose.discovery.dto.DiscoveryDtos.Shelf;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Home-page discovery rows. All exclude books already on the caller's shelves. */
@RestController
@RequestMapping("/api/discover")
@Validated
public class DiscoveryController {

    private final DiscoveryService discovery;

    public DiscoveryController(DiscoveryService discovery) {
        this.discovery = discovery;
    }

    @GetMapping("/trending")
    public ApiResponse<Shelf> trending(@RequestParam(defaultValue = "12") @Min(1) @Max(30) int limit,
                                       @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(discovery.trending(user.id(), limit));
    }

    @GetMapping("/favourite-genres")
    public ApiResponse<Shelf> favouriteGenres(@RequestParam(defaultValue = "12") @Min(1) @Max(30) int limit,
                                              @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(discovery.popularInFavouriteGenres(user.id(), limit));
    }

    @GetMapping("/hidden-gems")
    public ApiResponse<Shelf> hiddenGems(@RequestParam(defaultValue = "12") @Min(1) @Max(30) int limit,
                                         @AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(discovery.hiddenGems(user.id(), limit));
    }
}
