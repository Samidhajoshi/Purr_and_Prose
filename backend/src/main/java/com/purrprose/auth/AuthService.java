package com.purrprose.auth;

import com.purrprose.auth.dto.AuthResponse;
import com.purrprose.auth.dto.LoginRequest;
import com.purrprose.auth.dto.RegisterRequest;
import com.purrprose.common.exception.ApiException;
import com.purrprose.preference.UserPreferences;
import com.purrprose.preference.UserPreferencesRepository;
import com.purrprose.config.AppProperties;
import com.purrprose.security.AuthThrottle;
import com.purrprose.security.JwtService;
import com.purrprose.security.UserPrincipal;
import com.purrprose.user.User;
import com.purrprose.user.UserRepository;
import com.purrprose.user.dto.UserDto;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final UserPreferencesRepository preferences;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuthThrottle throttle;
    private final AppProperties.Throttle limits;

    public AuthService(UserRepository users, UserPreferencesRepository preferences, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService, AuthThrottle throttle,
                       AppProperties props) {
        this.users = users;
        this.preferences = preferences;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.throttle = throttle;
        this.limits = props.throttle();
    }

    /** Creates the user and their (empty) preference profile in one transaction. */
    @Transactional
    public AuthResponse register(RegisterRequest req, String clientIp) {
        String ipKey = "register:" + clientIp;
        throttle.check(ipKey, limits.registrationsPerIp());
        throttle.record(ipKey);   // every attempt counts, successful or not: this limits sign-up spam
        String email = normaliseEmail(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw emailTaken();
        }
        User user = new User(email, passwordEncoder.encode(req.password()), req.displayName().trim());
        try {
            user = users.saveAndFlush(user);   // flush so a concurrent duplicate hits the UNIQUE index here
        } catch (DataIntegrityViolationException race) {
            throw emailTaken();
        }
        preferences.save(new UserPreferences(user));
        return tokenFor(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req, String clientIp) {
        String email = normaliseEmail(req.email());
        // Two keys: one account from one address (guessing a password), and one address overall (trying many accounts).
        String accountKey = "login:" + email + "|" + clientIp;
        String ipKey = "login-ip:" + clientIp;
        throttle.check(accountKey, limits.loginFailuresPerAccount());
        throttle.check(ipKey, limits.loginFailuresPerIp());
        Authentication auth;
        try {
            // Throws BadCredentialsException (-> 401) for unknown email or wrong password alike: no user enumeration.
            auth = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, req.password()));
        } catch (AuthenticationException failed) {
            throttle.record(accountKey);
            throttle.record(ipKey);
            throw failed;
        }
        throttle.reset(accountKey);
        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        User user = users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User"));
        return tokenFor(user);
    }

    /** Issues a fresh session for {@code user}, e.g. after a password change revoked the old ones. */
    public AuthResponse tokenFor(User user) {
        JwtService.IssuedToken issued = jwtService.issue(UserPrincipal.from(user), user.getTokenVersion());
        return new AuthResponse(issued.token(), issued.expiresAt(), UserDto.from(user));
    }

    static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static ApiException emailTaken() {
        return ApiException.conflict("EMAIL_TAKEN", "An account with that email already exists.");
    }
}
