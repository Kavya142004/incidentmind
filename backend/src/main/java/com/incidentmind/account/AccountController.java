package com.incidentmind.account;

import com.incidentmind.common.PageOut;
import com.incidentmind.common.RateLimiter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Everything about the own account. */
@RestController
@RequestMapping("/api/v1")
public class AccountController {

    record ProfileIn(@Size(min = 2, max = 100) String fullName, @Pattern(regexp = "system|light|dark") String theme,
            Boolean notificationsEnabled) {}

    record PasswordIn(@NotBlank String currentPassword, @NotNull @Size(min = 10, max = 72) String newPassword) {}

    record NotificationsOut(List<Notification> items, long total, int page, int pageSize, long unread) {}

    private final CurrentUser current;
    private final UserRepository users;
    private final NotificationRepository notifications;
    private final SessionService sessions;
    private final AuthController auth;
    private final RateLimiter limiter;

    public AccountController(CurrentUser current, UserRepository users, NotificationRepository notifications,
            SessionService sessions, AuthController auth, RateLimiter limiter) {
        this.current = current;
        this.users = users;
        this.notifications = notifications;
        this.sessions = sessions;
        this.auth = auth;
        this.limiter = limiter;
    }

    @GetMapping("/me")
    public UserOut me() {
        return UserOut.of(current.get());
    }

    @PatchMapping("/me")
    public UserOut change(@Valid @RequestBody ProfileIn form) {
        User user = current.get();
        if (form.fullName != null) {
            user.setFullName(form.fullName.strip());
        }
        if (form.theme != null) {
            user.setTheme(form.theme);
        }
        if (form.notificationsEnabled != null) {
            user.setNotificationsEnabled(form.notificationsEnabled);
        }
        return UserOut.of(users.save(user));
    }

    /** Signs out every other device and starts a new session here. */
    @PostMapping("/me/password")
    public ResponseEntity<AuthController.SessionOut> password(@Valid @RequestBody PasswordIn form) {
        User user = current.get();
        limiter.check("password:" + user.getId(), 5);
        return auth.send(HttpStatus.OK, sessions.changePassword(user, form.currentPassword, form.newPassword));
    }

    @GetMapping("/notifications")
    public NotificationsOut notifications(@RequestParam(name = "unread_only", defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "1") int page, @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        UUID user = current.get().getId();
        var list = PageOut.of(notifications.of(user, unreadOnly, PageOut.request(page, pageSize)), n -> n);
        long unread = notifications.countByUserIdAndReadAtIsNull(user);
        return new NotificationsOut(list.items(), list.total(), list.page(), list.pageSize(), unread);
    }

    @PostMapping("/notifications/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void markRead(@RequestParam(name = "notification_id", required = false) UUID id) {
        notifications.markRead(current.get().getId(), id, Instant.now());
    }
}
