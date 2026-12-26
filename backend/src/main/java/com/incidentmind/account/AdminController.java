package com.incidentmind.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.incidentmind.common.ApiException;
import com.incidentmind.common.PageOut;
import com.incidentmind.incident.Team;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    record UserIn(User.Role role, Team team, @JsonProperty("is_active") Boolean active) {}

    record ActorOut(UUID id, String fullName) {}

    record AuditOut(Long id, String action, String target, Map<String, String> detail, Instant createdAt, ActorOut actor) {}

    private final CurrentUser current;
    private final UserRepository users;
    private final RefreshTokenRepository tokens;
    private final AuditLogRepository logs;
    private final AuditService audit;

    public AdminController(CurrentUser current, UserRepository users, RefreshTokenRepository tokens,
            AuditLogRepository logs, AuditService audit) {
        this.current = current;
        this.users = users;
        this.tokens = tokens;
        this.logs = logs;
        this.audit = audit;
    }

    @GetMapping("/users")
    public PageOut<UserOut> users(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) User.Role role,
            @RequestParam(defaultValue = "1") int page, @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        current.admin();
        return PageOut.of(users.search(q, role, PageOut.request(page, pageSize)), UserOut::of);
    }

    @PatchMapping("/users/{id}")
    @Transactional
    public UserOut change(@PathVariable UUID id, @RequestBody UserIn form) {
        User admin = current.admin();
        if (id.equals(admin.getId())) {
            throw ApiException.badRequest("You cannot change your own role or status.");
        }
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User not found."));
        if (form.role != null) {
            user.setRole(form.role);
        }
        if (form.team != null) {
            user.setTeam(form.team);
        }
        if (form.active != null) {
            user.setActive(form.active);
            if (!form.active) {
                tokens.revokeAll(user, Instant.now());
            }
        }
        String detail = "%s, %s".formatted(user.getRole(), user.isActive() ? "active" : "not active");
        audit.add(admin, "user.updated", user.getEmail(), detail);
        return UserOut.of(user);
    }

    @GetMapping("/audit")
    public PageOut<AuditOut> audit(@RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page, @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        current.admin();
        return PageOut.of(logs.search(q, PageOut.request(page, pageSize)), log -> {
            User actor = log.getActor();
            var by = actor == null ? null : new ActorOut(actor.getId(), actor.getFullName());
            Map<String, String> detail = log.getDetail().isEmpty() ? Map.of() : Map.of("change", log.getDetail());
            return new AuditOut(log.getId(), log.getAction(), log.getTarget(), detail, log.getCreatedAt(), by);
        });
    }
}
