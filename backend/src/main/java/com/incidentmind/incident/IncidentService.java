package com.incidentmind.incident;

import com.incidentmind.account.AuditService;
import com.incidentmind.account.NotificationService;
import com.incidentmind.account.User;
import com.incidentmind.account.UserRepository;
import com.incidentmind.calendar.CalendarService;
import com.incidentmind.common.ApiException;
import com.incidentmind.incident.Incident.Status;
import com.incidentmind.live.IncidentChanged;
import com.incidentmind.ml.DeadlineModel;
import com.incidentmind.ml.DeadlineModel.Risk;
import com.incidentmind.ml.SentenceModel;
import com.incidentmind.ml.TextModel;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The rules of the service desk. */
@Service
@Transactional
public class IncidentService {

    static final Set<Status> OPEN = Set.of(Status.NEW, Status.ACTIVE, Status.WAITING);

    // Chosen with pairs of questions from AskUbuntu, see ml/test_similar.py
    private static final double SAME_PROBLEM = 0.55; // three different people within one hour are needed as well
    private static final double HELPFUL = 0.5;
    private static final Limit MEMORY = Limit.of(5000);
    private static final int OUTBREAK_PEOPLE = 3;
    private static final Duration OUTBREAK_TIME = Duration.ofMinutes(60);

    /** A solved incident that is similar to a text. */
    public record Similar(Long id, String title, String solution, double similarity) {}

    /** What findSimilar needs to know of a solved incident. */
    public record Solved(Long id, String title, String solution, float[] meaning) {}

    private final IncidentRepository incidents;
    private final OutbreakRepository outbreaks;
    private final UserRepository users;
    private final NotificationService notifications;
    private final AuditService audit;
    private final TextModel texts;
    private final SentenceModel sentences;
    private final DeadlineModel deadlines;
    private final LateShares lateShares;
    private final CalendarService calendar;
    private final ApplicationEventPublisher events;

    public IncidentService(IncidentRepository incidents, OutbreakRepository outbreaks, UserRepository users,
            NotificationService notifications, AuditService audit, TextModel texts, SentenceModel sentences,
            DeadlineModel deadlines, LateShares lateShares, CalendarService calendar, ApplicationEventPublisher events) {
        this.incidents = incidents;
        this.outbreaks = outbreaks;
        this.users = users;
        this.notifications = notifications;
        this.audit = audit;
        this.texts = texts;
        this.sentences = sentences;
        this.deadlines = deadlines;
        this.lateShares = lateShares;
        this.calendar = calendar;
        this.events = events;
    }

    public Incident report(User reporter, String title, String description, int priority, Instant now) {
        var answer = texts.route(title + " " + description);
        var incident = new Incident(reporter, title.strip(), description.strip(), priority, answer,
                sentences.read(title + ". " + description), calendar.hours(), now);
        incidents.save(incident);
        lookForOutbreak(incident, now);
        if (incident.getTeam() != null) {
            tellTeam(incident);
        }
        return changed(incident);
    }

    /** All open browsers get a message as soon as the transaction is saved. */
    private Incident changed(Incident incident) {
        events.publishEvent(new IncidentChanged(incident.getId(), incident.getReporter().getId()));
        return incident;
    }

    /** Do three or more people have the same problem within one hour? */
    private void lookForOutbreak(Incident incident, Instant now) {
        var same = new ArrayList<Incident>();
        for (var other : incidents.findByStatusInAndCreatedAtAfterOrderById(OPEN, now.minus(OUTBREAK_TIME))) {
            if (other.getMeaning() != null
                    && SentenceModel.similarity(incident.getMeaning(), other.getMeaning()) >= SAME_PROBLEM) {
                same.add(other); // the new incident finds itself too
            }
        }
        Outbreak group = same.stream().map(Incident::getOutbreak).filter(o -> o != null).findFirst().orElse(null);
        if (group == null) {
            var people = same.stream().map(i -> i.getReporter().getId()).collect(Collectors.toSet());
            if (people.size() < OUTBREAK_PEOPLE) {
                return;
            }
            group = outbreaks.save(new Outbreak(same.getFirst().getTitle(), now));
            for (User agent : users.findAll()) {
                if (agent.isAgent()) {
                    notifications.send(agent, "Outbreak: " + group.getTitle(),
                            people.size() + " people reported the same problem within one hour.",
                            "/app/outbreaks");
                }
            }
        }
        for (var member : same) {
            if (member.getOutbreak() == null) {
                member.joinOutbreak(group, now);
            }
        }
    }

    /** Solved incidents with a similar meaning, also when the words are different. */
    @Transactional(readOnly = true)
    public List<Similar> findSimilar(String text, Long except) {
        return text.isBlank() ? List.of() : findSimilar(sentences.read(text), except);
    }

    @Transactional(readOnly = true)
    public List<Similar> findSimilar(float[] meaning, Long except) {
        return incidents.findSolved(MEMORY).stream()
                .filter(i -> !i.id.equals(except))
                .map(i -> new Similar(i.id, i.title, i.solution, SentenceModel.similarity(meaning, i.meaning)))
                .filter(s -> s.similarity >= HELPFUL)
                .sorted(Comparator.comparingDouble(Similar::similarity).reversed())
                .limit(3)
                .toList();
    }

    /** Incidents from version 1 have no meaning yet. */
    @EventListener(ApplicationReadyEvent.class)
    public void readOldIncidents() {
        incidents.findByMeaningIsNull().forEach(i -> i.setMeaning(sentences.read(i.getTitle() + ". " + i.getDescription())));
    }

    /** Only for open incidents that are still in time. */
    public Risk risk(Incident i, Instant now) {
        if (!i.getStatus().isOpen() || i.isLate(now)) {
            return null;
        }
        var hoursOfWork = calendar.hours();
        var local = now.atZone(hoursOfWork.zone());
        double hours = Duration.between(i.getCreatedAt(), now).toMinutes() / 60.0;
        return deadlines.risk(deadlines.chance(i.getPriority(), hours, i.getHandovers(), i.getReopened(),
                i.getStatus() == Status.WAITING ? 1 : 0, i.getAssignee() != null ? 1 : 0,
                local.getDayOfWeek().getValue() - 1, local.getHour(),
                hoursOfWork.between(i.getCreatedAt(), now).toMinutes() / 60.0, i.getUpdates(),
                lateShares.of(i.getTeam(), now)));
    }

    public Incident take(User agent, Long id, Instant now) {
        var incident = find(id);
        incident.take(agent, calendar.hours(), now);
        tellReporter(incident, "Somebody works on it", agent.getFullName() + " works on “" + incident.getTitle() + "”.");
        return changed(incident);
    }

    public Incident handOver(User agent, Long id, Team team, Instant now) {
        var incident = find(id);
        incident.handOver(agent, team, calendar.hours(), now);
        tellTeam(incident);
        return changed(incident);
    }

    public Incident waitForReporter(User agent, Long id, String question, Instant now) {
        var incident = find(id);
        incident.waitForReporter(agent, question, now);
        tellReporter(incident, "Your answer is needed", question);
        return changed(incident);
    }

    public Incident resolve(User agent, Long id, String solution, Instant now) {
        var incident = find(id);
        incident.resolve(agent, solution, calendar.hours(), now);
        audit.add(agent, "incident.solved", "Incident " + id, "");
        tellReporter(incident, "Solved: " + incident.getTitle(), "Please check if it works again.");
        return changed(incident);
    }

    public Incident confirm(User user, Long id, boolean works, String text, Instant now) {
        var incident = find(id);
        if (!incident.getReporter().getId().equals(user.getId())) {
            throw ApiException.forbidden("Only the person who reported it can confirm the solution.");
        }
        incident.confirm(user, works, text, now);
        if (!works && incident.getAssignee() != null) {
            notifications.send(incident.getAssignee(), "Opened again: " + incident.getTitle(), text, link(incident));
        }
        return changed(incident);
    }

    public Incident comment(User author, Long id, String text, Instant now) {
        var incident = findFor(author, id);
        incident.comment(author, text, calendar.hours(), now);
        if (!author.getId().equals(incident.getReporter().getId())) {
            tellReporter(incident, "New comment", text);
        } else if (incident.getAssignee() != null) {
            notifications.send(incident.getAssignee(), "New comment", text, link(incident));
        }
        return changed(incident);
    }

    /** One solution for everybody who reported the same problem. Returns how many were solved. */
    public int resolveOutbreak(User agent, Long id, String solution, Instant now) {
        var outbreak = outbreaks.findById(id).orElseThrow(() -> ApiException.notFound("Outbreak not found."));
        if (outbreak.getResolvedAt() != null) {
            throw ApiException.conflict("This outbreak is already solved.");
        }
        outbreak.resolve(now);
        var open = incidents.findByOutbreakId(id).stream().filter(i -> i.getStatus().isOpen()).toList();
        open.forEach(incident -> resolve(agent, incident.getId(), solution, now));
        audit.add(agent, "outbreak.solved", outbreak.getTitle(), open.size() + " incidents");
        return open.size();
    }

    /** Employees see only their own incidents. For others it looks as if it does not exist. */
    @Transactional(readOnly = true)
    public Incident findFor(User user, Long id) {
        var incident = find(id);
        if (!user.isAgent() && !incident.getReporter().getId().equals(user.getId())) {
            throw ApiException.notFound("Incident not found.");
        }
        return incident;
    }

    private Incident find(Long id) {
        return incidents.findWithEventsById(id).orElseThrow(() -> ApiException.notFound("Incident not found."));
    }

    private void tellReporter(Incident incident, String title, String text) {
        notifications.send(incident.getReporter(), shorten(title, 200), shorten(text, 500), link(incident));
    }

    private void tellTeam(Incident incident) {
        String title = "New for %s".formatted(incident.getTeam().label());
        for (User agent : users.findByTeamAndIsActiveTrue(incident.getTeam())) {
            notifications.send(agent, title, incident.getTitle(), link(incident));
        }
    }

    private static String link(Incident incident) {
        return "/app/incidents/" + incident.getId();
    }

    private static String shorten(String text, int length) {
        return text.length() <= length ? text : text.substring(0, length - 1) + "…";
    }
}
