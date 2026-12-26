package com.incidentmind.account;

import com.incidentmind.common.ApiException;
import com.incidentmind.common.AppSettings;
import com.incidentmind.common.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    // BCrypt reads only 72 bytes of a password
    record RegisterIn(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(min = 2, max = 100) String fullName,
            @NotNull @Size(min = 10, max = 72) String password) {}

    record LoginIn(@NotBlank String email, @NotBlank @Size(max = 128) String password) {}

    record SessionOut(String accessToken, UserOut user) {}

    private static final String COOKIE = "refresh_token";
    private static final String COOKIE_PATH = "/api/v1/auth";

    private final SessionService sessions;
    private final RateLimiter limiter;
    private final AppSettings settings;

    public AuthController(SessionService sessions, RateLimiter limiter, AppSettings settings) {
        this.sessions = sessions;
        this.limiter = limiter;
        this.settings = settings;
    }

    @PostMapping("/register")
    public ResponseEntity<SessionOut> register(@Valid @RequestBody RegisterIn form, HttpServletRequest request) {
        limiter.check("auth:" + request.getRemoteAddr(), settings.loginsPerMinute());
        return send(HttpStatus.CREATED, sessions.register(form.email, form.fullName, form.password));
    }

    @PostMapping("/login")
    public ResponseEntity<SessionOut> login(@Valid @RequestBody LoginIn form, HttpServletRequest request) {
        limiter.check("auth:" + request.getRemoteAddr(), settings.loginsPerMinute());
        return send(HttpStatus.OK, sessions.login(form.email, form.password));
    }

    @PostMapping("/refresh")
    public ResponseEntity<SessionOut> refresh(@CookieValue(name = COOKIE, required = false) String token) {
        if (token == null) {
            throw ApiException.unauthorized("Sign in to continue.");
        }
        return send(HttpStatus.OK, sessions.refresh(token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = COOKIE, required = false) String token) {
        if (token != null) {
            sessions.logout(token);
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    /** JavaScript cannot read the cookie (HttpOnly) and other websites cannot send it (Strict). */
    ResponseEntity<SessionOut> send(HttpStatus status, SessionService.Session session) {
        String cookie = cookie(session.refreshToken(), Duration.ofDays(settings.refreshTokenDays()));
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(new SessionOut(session.accessToken(), UserOut.of(session.user())));
    }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from(COOKIE, value).path(COOKIE_PATH).maxAge(age).httpOnly(true)
                .secure(settings.production()).sameSite("Strict").build().toString();
    }
}
