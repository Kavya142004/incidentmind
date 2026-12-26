package com.incidentmind.incident;

import com.incidentmind.ml.DeadlineModel;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** How often did each team miss its deadlines in the last 90 days? The deadline model needs this. */
@Component
class LateShares {

    private static final Duration MEMORY = Duration.ofDays(90);
    private static final Duration KEEP = Duration.ofMinutes(5);

    record TeamCount(Team team, long solved, long late) {}

    private final IncidentRepository incidents;
    private final DeadlineModel deadlines;
    private Map<Team, Double> shares = Map.of();
    private Instant readAt = Instant.EPOCH;

    LateShares(IncidentRepository incidents, DeadlineModel deadlines) {
        this.incidents = incidents;
        this.deadlines = deadlines;
    }

    synchronized double of(Team team, Instant now) {
        if (Duration.between(readAt, now).abs().compareTo(KEEP) > 0) {
            shares = incidents.countLate(now.minus(MEMORY)).stream()
                    .collect(Collectors.toMap(TeamCount::team, c -> deadlines.teamLate(c.solved, c.late)));
            readAt = now;
        }
        return shares.getOrDefault(team, deadlines.teamLate(0, 0)); // team can be null
    }
}
