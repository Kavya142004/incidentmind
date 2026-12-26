package com.incidentmind.account;

import com.incidentmind.common.ApiException;
import com.incidentmind.common.AppSettings;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sign up, sign in and stay signed in. */
@Service
@Transactional
public class SessionService {

    /** A short access token for the requests and a long refresh token for the cookie. */
    public record Session(User user, String accessToken, String refreshToken) {}

    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final AuditService audit;
    private final PasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final AppSettings settings;
    private final SecureRandom random = new SecureRandom();
    private final String unknownUserHash;

    public SessionService(UserRepository users, RefreshTokenRepository tokens, AuditService audit,
            PasswordEncoder passwords, JwtEncoder encoder, AppSettings settings) {
        this.users = users;
        this.tokens = tokens;
        this.audit = audit;
        this.passwords = passwords;
        this.encoder = encoder;
        this.settings = settings;
        this.unknownUserHash = passwords.encode("nobody has this password");
    }

    public Session register(String email, String fullName, String password) {
        var user = new User(email.toLowerCase(), fullName.strip(), passwords.encode(password));
        user.setLastLoginAt(Instant.now());
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException error) { // the UNIQUE rule of the database decides
            throw ApiException.conflict("An account with this email already exists.");
        }
        audit.add(user, "user.registered", user.getEmail(), "");
        return start(user);
    }

    public Session login(String email, String password) {
        User user = users.findByEmail(email.toLowerCase()).orElse(null);
        // An unknown email takes the same time, so nobody can find out which emails exist.
        String hash = user == null ? unknownUserHash : user.getPasswordHash();
        if (!passwords.matches(password, hash) || user == null) {
            throw ApiException.unauthorized("Email or password is incorrect.");
        }
        if (!user.isActive()) {
            throw ApiException.unauthorized("This account is not active. Contact an administrator.");
        }
        user.setLastLoginAt(Instant.now());
        return start(user);
    }

    public Session refresh(String refreshToken) {
        Instant now = Instant.now();
        RefreshToken token = tokens.findByTokenHash(hash(refreshToken))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> ApiException.unauthorized("Your session has expired. Sign in again."));
        token.endSoon(now);
        return start(token.getUser());
    }

    public void logout(String refreshToken) {
        tokens.revoke(hash(refreshToken), Instant.now());
    }

    public Session changePassword(User user, String current, String next) {
        if (!passwords.matches(current, user.getPasswordHash())) {
            throw ApiException.badRequest("The current password is incorrect.");
        }
        user.setPasswordHash(passwords.encode(next));
        users.save(user);
        tokens.revokeAll(user, Instant.now());
        audit.add(user, "user.password_changed", user.getEmail(), "");
        return start(user);
    }

    private Session start(User user) {
        byte[] bytes = new byte[48];
        random.nextBytes(bytes);
        String refreshToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        tokens.save(new RefreshToken(user, hash(refreshToken), now.plus(Duration.ofDays(settings.refreshTokenDays()))));

        var claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofMinutes(settings.accessTokenMinutes())))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Session(user, accessToken, refreshToken);
    }

    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error); // every Java has SHA-256
        }
    }
}
