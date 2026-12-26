package com.incidentmind.incident;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Many people report the same problem at the same time, for example a broken printer server. */
@Entity
@Table(name = "outbreaks")
public class Outbreak {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private Instant createdAt;
    private Instant resolvedAt;

    protected Outbreak() {}

    public Outbreak(String title, Instant createdAt) {
        this.title = title;
        this.createdAt = createdAt;
    }

    public void resolve(Instant now) {
        resolvedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }
}
