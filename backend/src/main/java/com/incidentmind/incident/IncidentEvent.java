package com.incidentmind.incident;

import com.incidentmind.account.User;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** One line in the history: a comment of a person or a change of the state. */
@Entity
@Table(name = "incident_events")
public class IncidentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    private User author; // null: the application

    private boolean comment;
    private String text;
    private Instant createdAt;

    protected IncidentEvent() {}

    IncidentEvent(Incident incident, User author, boolean comment, String text, Instant createdAt) {
        this.incident = incident;
        this.author = author;
        this.comment = comment;
        this.text = text;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public User getAuthor() {
        return author;
    }

    public boolean isComment() {
        return comment;
    }

    public String getText() {
        return text;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
