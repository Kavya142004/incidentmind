package com.incidentmind.account;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.UUID;

/** What the browser may know about a user. The password hash is not here. */
public record UserOut(UUID id, String email, String fullName, String role, String team,
        @JsonProperty("is_active") boolean active, String theme, boolean notificationsEnabled,
        Instant createdAt, Instant lastLoginAt) {

    public static UserOut of(User u) {
        return new UserOut(u.getId(), u.getEmail(), u.getFullName(), u.getRole().name(),
                u.getTeam() == null ? null : u.getTeam().name(), u.isActive(), u.getTheme(),
                u.isNotificationsEnabled(), u.getCreatedAt(), u.getLastLoginAt());
    }
}
