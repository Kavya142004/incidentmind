package com.incidentmind.incident;

import com.incidentmind.account.User;
import com.incidentmind.calendar.WorkingHours;
import com.incidentmind.common.ApiException;
import com.incidentmind.ml.TextModel;
import com.incidentmind.ml.VectorConverter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Formula;

/**
 * NEW → ACTIVE → RESOLVED → CLOSED, with WAITING while the reporter has to answer. The methods below are
 * the only way to change the state, so a wrong step is not possible.
 */
@Entity
@Table(name = "incidents")
public class Incident {

    public enum Status {
        NEW, ACTIVE, WAITING, RESOLVED, CLOSED;

        public boolean isOpen() {
            return this == NEW || this == ACTIVE || this == WAITING;
        }
    }

    /** Hours until the deadline for priority 1 (critical) to 4 (low): two and five days of 9 hours. */
    static final int[] HOURS = {4, 8, 18, 45};
    private static final int AROUND_THE_CLOCK = 2; // priority 1 and 2 do not wait for the next working day

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    private Team team;

    @Enumerated(EnumType.STRING)
    private Team suggestedTeam;

    private double certainty;
    private int priority;

    @Enumerated(EnumType.STRING)
    private Status status = Status.NEW;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY)
    private User assignee;

    @ManyToOne(fetch = FetchType.LAZY)
    private Outbreak outbreak;

    private int handovers;
    private int reopened;

    @Column(columnDefinition = "TEXT")
    private String solution;

    private Instant createdAt;
    private Instant dueAt;
    private Instant resolvedAt;
    private Instant waitingSince;

    @Convert(converter = VectorConverter.class)
    private float[] meaning; // see SentenceModel

    @Formula("(select count(*) from incident_events e where e.incident_id = id)")
    private int updates;

    @Version
    private int version;

    @OneToMany(mappedBy = "incident", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<IncidentEvent> events = new ArrayList<>();

    protected Incident() {}

    public Incident(User reporter, String title, String description, int priority, TextModel.Answer answer,
            float[] meaning, WorkingHours hours, Instant now) {
        this.reporter = reporter;
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.suggestedTeam = answer.team();
        this.certainty = answer.certainty();
        this.team = answer.sure() ? answer.team() : null; // unsure: a person decides
        this.meaning = meaning;
        this.createdAt = now;
        this.dueAt = addTime(now, Duration.ofHours(HOURS[priority - 1]), hours);
        String to = team == null ? "The team is not clear" : "Sent to " + team.label();
        note(null, "Reported. %s (%.0f%% sure)".formatted(to, certainty * 100), now);
    }

    private Instant addTime(Instant from, Duration time, WorkingHours hours) {
        return priority <= AROUND_THE_CLOCK ? from.plus(time) : hours.add(from, time);
    }

    /** The service desk could do nothing while it waited, so the deadline moves by the same time. */
    private void stopWaiting(WorkingHours hours, Instant now) {
        if (waitingSince != null) {
            var waited = priority <= AROUND_THE_CLOCK ? Duration.between(waitingSince, now)
                    : hours.between(waitingSince, now);
            dueAt = addTime(dueAt, waited, hours);
            waitingSince = null;
        }
    }

    public void take(User agent, WorkingHours hours, Instant now) {
        mustBeOpen();
        stopWaiting(hours, now);
        assignee = agent;
        status = Status.ACTIVE;
        if (team == null) {
            team = agent.getTeam() == null ? suggestedTeam : agent.getTeam();
        }
        note(agent, "Works on it now", now);
    }

    /** Another team gets the incident. This costs time, so the application counts it. */
    public void handOver(User agent, Team next, WorkingHours hours, Instant now) {
        mustBeOpen();
        if (next == team) {
            throw ApiException.badRequest("The incident is already with this team.");
        }
        stopWaiting(hours, now);
        handovers += team == null ? 0 : 1; // the first choice is not a handover
        team = next;
        assignee = null;
        status = Status.NEW;
        note(agent, "Sent to " + next.label(), now);
    }

    public void waitForReporter(User agent, String question, Instant now) {
        mustBeOpen();
        if (status != Status.WAITING) {
            status = Status.WAITING;
            waitingSince = now;
        }
        events.add(new IncidentEvent(this, agent, true, question, now));
    }

    public void resolve(User agent, String text, WorkingHours hours, Instant now) {
        mustBeOpen();
        stopWaiting(hours, now);
        assignee = assignee == null ? agent : assignee;
        status = Status.RESOLVED;
        solution = text;
        resolvedAt = now;
        note(agent, "Solved", now);
    }

    /** The reporter says if the solution works. */
    public void confirm(User user, boolean works, String text, Instant now) {
        if (status != Status.RESOLVED) {
            throw ApiException.conflict("This incident is not solved yet.");
        }
        if (works) {
            status = Status.CLOSED;
            note(user, "Closed, the solution works", now);
        } else {
            status = Status.ACTIVE;
            resolvedAt = null;
            reopened++;
            note(user, "Opened again: " + text, now);
        }
    }

    public void comment(User author, String text, WorkingHours hours, Instant now) {
        if (status == Status.CLOSED) {
            throw ApiException.conflict("This incident is closed.");
        }
        if (status == Status.WAITING && author.getId().equals(reporter.getId())) {
            status = Status.ACTIVE; // the answer is here
            stopWaiting(hours, now);
        }
        events.add(new IncidentEvent(this, author, true, text, now));
    }

    public void joinOutbreak(Outbreak group, Instant now) {
        outbreak = group;
        note(null, "Part of an outbreak: " + group.getTitle(), now);
    }

    private void note(User author, String text, Instant now) {
        events.add(new IncidentEvent(this, author, false, text, now));
    }

    private void mustBeOpen() {
        if (!status.isOpen()) {
            throw ApiException.conflict("This incident is already solved.");
        }
    }

    public boolean isLate(Instant now) {
        Instant end = resolvedAt != null ? resolvedAt : waitingSince != null ? waitingSince : now;
        return end.isAfter(dueAt);
    }

    public float[] getMeaning() {
        return meaning;
    }

    public void setMeaning(float[] meaning) {
        this.meaning = meaning;
    }

    public int getUpdates() {
        return updates;
    }

    public String text() {
        return title + " " + description;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public Team getTeam() {
        return team;
    }

    public Team getSuggestedTeam() {
        return suggestedTeam;
    }

    public double getCertainty() {
        return certainty;
    }

    public int getPriority() {
        return priority;
    }

    public Status getStatus() {
        return status;
    }

    public User getReporter() {
        return reporter;
    }

    public User getAssignee() {
        return assignee;
    }

    public Outbreak getOutbreak() {
        return outbreak;
    }

    public int getHandovers() {
        return handovers;
    }

    public int getReopened() {
        return reopened;
    }

    public String getSolution() {
        return solution;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public List<IncidentEvent> getEvents() {
        return events;
    }
}
