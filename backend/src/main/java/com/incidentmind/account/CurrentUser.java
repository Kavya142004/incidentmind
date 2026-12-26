package com.incidentmind.account;

import com.incidentmind.common.ApiException;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The person who sent the request. The token has only the id. Role and status come from the database,
 * so a change by the administrator counts at once.
 */
@Component
public class CurrentUser {

    private final UserRepository users;

    public CurrentUser(UserRepository users) {
        this.users = users;
    }

    public User get() {
        String id = SecurityContextHolder.getContext().getAuthentication().getName();
        return users.findById(UUID.fromString(id))
                .filter(User::isActive)
                .orElseThrow(() -> ApiException.unauthorized("Sign in to continue."));
    }

    public User agent() {
        User user = get();
        if (!user.isAgent()) {
            throw ApiException.forbidden("Only the service desk can do this.");
        }
        return user;
    }

    public User admin() {
        User user = get();
        if (user.getRole() != User.Role.admin) {
            throw ApiException.forbidden("Only an administrator can do this.");
        }
        return user;
    }
}
