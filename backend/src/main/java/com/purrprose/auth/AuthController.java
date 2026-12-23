package com.purrprose.auth;

import jakarta.servlet.http.HttpServletRequest;
import com.purrprose.auth.dto.AuthResponse;
import com.purrprose.auth.dto.LoginRequest;
import com.purrprose.auth.dto.RegisterRequest;
import com.purrprose.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return ApiResponse.ok(authService.register(request, clientIp(http)));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return ApiResponse.ok(authService.login(request, clientIp(http)));
    }

    /**
     * The TCP peer address. X-Forwarded-For is deliberately ignored: any client can set it. Behind a trusted
     * reverse proxy, enable {@code server.forward-headers-strategy=native} so the servlet container resolves it.
     */
    private static String clientIp(HttpServletRequest http) {
        return http.getRemoteAddr();
    }
}
