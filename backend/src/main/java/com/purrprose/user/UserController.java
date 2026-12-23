package com.purrprose.user;

import com.purrprose.auth.dto.AuthResponse;
import com.purrprose.common.ApiResponse;
import com.purrprose.security.UserPrincipal;
import com.purrprose.user.dto.ChangePasswordRequest;
import com.purrprose.user.dto.UpdateProfileRequest;
import com.purrprose.user.dto.UserDto;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Profile management for the signed-in user. */
@RestController
@RequestMapping("/api/users/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ApiResponse<UserDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(userService.get(principal.id()));
    }

    @PatchMapping
    public ApiResponse<UserDto> update(@AuthenticationPrincipal UserPrincipal principal,
                                       @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.ok(userService.updateProfile(principal.id(), request));
    }

    /** Changes the password, signs out every other session and returns a fresh token for this one. */
    @PutMapping("/password")
    public ApiResponse<AuthResponse> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                                    @Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.ok(userService.changePassword(principal.id(), request));
    }
}
