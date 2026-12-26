package com.incidentmind.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Only the hash is saved, so a stolen database gives nobody a working session. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken {

    @Id
    private UUID id = UUID.randomUUID();

    @ManyToOne(optional = false)
    private User user;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(length = 64)
    private String tokenHash;

    private Instant expiresAt;
    private Instant revokedAt;

    protected RefreshToken() {}

    public RefreshToken(User user, String tokenHash, Instant expiresAt) {
        this.user = user;
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(Instant now) {
        return revokedAt == null && expiresAt.isAfter(now) && user.isActive();
    }

    /** The old token works for a few more seconds, in case the page was reloaded too early. */
    public void endSoon(Instant now) {
        Instant soon = now.plusSeconds(30);
        expiresAt = expiresAt.isBefore(soon) ? expiresAt : soon;
    }

    public User getUser() {
        return user;
    }
}
