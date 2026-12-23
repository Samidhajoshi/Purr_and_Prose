package com.purrprose.preference;

import com.purrprose.common.ApiResponse;
import com.purrprose.preference.dto.PreferenceDtos.OnboardingRequest;
import com.purrprose.preference.dto.PreferenceDtos.PreferencesDto;
import com.purrprose.preference.dto.PreferenceDtos.UpdatePreferences;
import com.purrprose.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PreferenceController {

    private final PreferenceService preferences;

    public PreferenceController(PreferenceService preferences) {
        this.preferences = preferences;
    }

    @GetMapping("/preferences")
    public ApiResponse<PreferencesDto> get(@AuthenticationPrincipal UserPrincipal user) {
        return ApiResponse.ok(preferences.get(user.id()));
    }

    @PutMapping("/preferences")
    public ApiResponse<PreferencesDto> update(@AuthenticationPrincipal UserPrincipal user,
                                              @Valid @RequestBody UpdatePreferences request) {
        return ApiResponse.ok(preferences.update(user.id(), request));
    }

    @PostMapping("/onboarding")
    public ApiResponse<PreferenceService.OnboardingResult> onboarding(@AuthenticationPrincipal UserPrincipal user,
                                                                      @Valid @RequestBody OnboardingRequest request) {
        return ApiResponse.ok(preferences.completeOnboarding(user.id(), request));
    }
}
