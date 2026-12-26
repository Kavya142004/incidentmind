package com.incidentmind.incident;

import com.incidentmind.account.User;
import com.incidentmind.ml.DeadlineModel.Risk;
import java.time.Instant;
import java.util.List;

/** One incident in a list. */
public record IncidentOut(Long id, String title, Team team, Team suggestedTeam, double certainty, int priority,
        Incident.Status status, String reporter, String assignee, Long outbreakId, Instant createdAt, Instant dueAt,
        Instant resolvedAt, boolean late, Risk risk) {

    public static IncidentOut of(Incident i, Risk risk, Instant now) {
        return new IncidentOut(i.getId(), i.getTitle(), i.getTeam(), i.getSuggestedTeam(), i.getCertainty(),
                i.getPriority(), i.getStatus(), i.getReporter().getFullName(), name(i.getAssignee()),
                i.getOutbreak() == null ? null : i.getOutbreak().getId(), i.getCreatedAt(), i.getDueAt(),
                i.getResolvedAt(), i.isLate(now), risk);
    }

    static String name(User user) {
        return user == null ? null : user.getFullName();
    }

    public record Event(Long id, String author, boolean comment, String text, Instant createdAt) {
        static Event of(IncidentEvent e) {
            return new Event(e.getId(), name(e.getAuthor()), e.isComment(), e.getText(), e.getCreatedAt());
        }
    }

    /** One incident with everything about it. */
    public record Detail(IncidentOut incident, String description, String solution, boolean mine, List<String> reasons,
            List<Event> events, List<IncidentService.Similar> similar) {}
}
