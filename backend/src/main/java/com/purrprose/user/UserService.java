package com.purrprose.user;

import com.purrprose.auth.AuthService;
import com.purrprose.auth.dto.AuthResponse;
import com.purrprose.common.exception.ApiException;
import com.purrprose.user.dto.ChangePasswordRequest;
import com.purrprose.user.dto.UpdateProfileRequest;
import com.purrprose.user.dto.UserDto;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    public UserService(UserRepository users, PasswordEncoder passwordEncoder, AuthService authService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.authService = authService;
    }

    @Transactional(readOnly = true)
    public UserDto get(Long userId) {
        return UserDto.from(load(userId));
    }

    @Transactional
    public UserDto updateProfile(Long userId, UpdateProfileRequest req) {
        User user = load(userId);
        user.setDisplayName(req.displayName().trim());
        return UserDto.from(user);
    }

    @Transactional
    /**
     * Changes the password and revokes every existing session (other devices, and a stolen token if any).
     * Returns a fresh session so the caller stays signed in.
     */
    public AuthResponse changePassword(Long userId, ChangePasswordRequest req) {
        User user = load(userId);
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WRONG_PASSWORD", "Your current password is incorrect.");
        }
        user.changePassword(passwordEncoder.encode(req.newPassword()));
        return authService.tokenFor(user);
    }

    User load(Long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }
}
