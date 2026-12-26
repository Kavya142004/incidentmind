package com.incidentmind.incident;

import com.incidentmind.account.CurrentUser;
import com.incidentmind.ml.DeadlineModel;
import com.incidentmind.ml.DeadlineModel.Risk;
import com.incidentmind.ml.SentenceModel;
import com.incidentmind.ml.TextModel;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class DashboardController {

    /** solved, inTime and averageHours are about the last 30 days */
    record Dashboard(int open, long unclear, long late, long highRisk, Map<Team, Long> teams, int solved, Double inTime,
            Double averageHours, List<IncidentOut> urgent) {}

    private final IncidentRepository incidents;
    private final IncidentService service;
    private final CurrentUser current;
    private final TextModel texts;
    private final DeadlineModel deadlines;
    private final SentenceModel sentences;

    public DashboardController(IncidentRepository incidents, IncidentService service, CurrentUser current,
            TextModel texts, DeadlineModel deadlines, SentenceModel sentences) {
        this.incidents = incidents;
        this.service = service;
        this.current = current;
        this.texts = texts;
        this.deadlines = deadlines;
        this.sentences = sentences;
    }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
        current.agent();
        Instant now = Instant.now();
        var open = incidents.findByStatusIn(IncidentService.OPEN).stream()
                .map(i -> IncidentOut.of(i, service.risk(i, now), now))
                .toList();
        var teams = open.stream().filter(i -> i.team() != null)
                .collect(Collectors.groupingBy(IncidentOut::team, Collectors.counting()));
        // Late ones first, then a high risk, then the nearest deadline
        var urgent = open.stream()
                .sorted(Comparator.comparing((IncidentOut i) -> !i.late())
                        .thenComparing(i -> i.risk() == null ? 0 : -i.risk().ordinal())
                        .thenComparing(IncidentOut::dueAt))
                .limit(7).toList();
        var solved = incidents.findByResolvedAtAfter(now.minus(Duration.ofDays(30)));
        var hours = solved.stream()
                .mapToDouble(i -> Duration.between(i.getCreatedAt(), i.getResolvedAt()).toMinutes() / 60.0).average();
        long inTime = solved.stream().filter(i -> !i.isLate(now)).count();
        return new Dashboard(open.size(), open.stream().filter(i -> i.team() == null).count(),
                open.stream().filter(IncidentOut::late).count(),
                open.stream().filter(i -> i.risk() == Risk.HIGH).count(), teams, solved.size(),
                solved.isEmpty() ? null : (double) inTime / solved.size(),
                hours.isPresent() ? hours.getAsDouble() : null, urgent);
    }

    /** The test results of all three models. */
    @GetMapping("/model-card")
    public Map<String, Object> modelCard() {
        current.get();
        return Map.of(
                "router", Map.of("training", texts.data().training(), "words", texts.data().words().size(),
                        "sure", texts.data().sure(), "test", texts.data().test()),
                "deadline", Map.of("training", deadlines.data().training(), "trees", deadlines.data().trees().size(),
                        "medium", deadlines.data().medium(), "high", deadlines.data().high(),
                        "test", deadlines.data().test()),
                "similar", sentences.testResults());
    }
}
