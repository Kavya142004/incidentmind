package com.incidentmind.incident;

import com.incidentmind.account.CurrentUser;
import com.incidentmind.account.User;
import com.incidentmind.common.PageOut;
import com.incidentmind.common.RateLimiter;
import com.incidentmind.incident.Incident.Status;
import com.incidentmind.ml.TextModel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    /** Easy questions for the reporter. Together they give the priority, like the ITIL matrix. */
    enum Who { COMPANY, TEAM, ME }

    enum Work { STOPPED, SLOW, NORMAL }

    record ReportIn(@NotBlank @Size(min = 5, max = 160) String title, @NotBlank @Size(min = 10, max = 5000) String description,
            @NotNull Who who, @NotNull Work work) {}

    record TextIn(@NotBlank @Size(min = 3, max = 2000) String text) {}

    record SuggestIn(@NotNull @Size(max = 5200) String text) {}

    record TeamIn(@NotNull Team team) {}

    record ConfirmIn(@NotNull Boolean works, @Size(max = 1900) String text) {}

    record Suggestion(TextModel.Answer answer, List<IncidentService.Similar> similar) {}

    private final IncidentService service;
    private final IncidentRepository incidents;
    private final TextModel texts;
    private final CurrentUser current;
    private final RateLimiter limiter;

    public IncidentController(IncidentService service, IncidentRepository incidents, TextModel texts,
            CurrentUser current, RateLimiter limiter) {
        this.service = service;
        this.incidents = incidents;
        this.texts = texts;
        this.current = current;
        this.limiter = limiter;
    }

    static int priority(Who who, Work work) {
        return Math.min(who.ordinal() + work.ordinal() + 1, 4);
    }

    /** While somebody writes: which team is it for, and did others have the same problem? */
    @PostMapping("/suggest")
    public Suggestion suggest(@Valid @RequestBody SuggestIn form) {
        limiter.check("suggest:" + current.get().getId(), 60);
        return new Suggestion(texts.route(form.text), service.findSimilar(form.text, null));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentOut report(@Valid @RequestBody ReportIn form) {
        User user = current.get();
        limiter.check("report:" + user.getId(), 10);
        Instant now = Instant.now();
        var incident = service.report(user, form.title, form.description, priority(form.who, form.work), now);
        return IncidentOut.of(incident, service.risk(incident, now), now);
    }

    /** Employees get their own incidents, the service desk gets all. */
    @GetMapping
    public PageOut<IncidentOut> list(@RequestParam(defaultValue = "open") String status,
            @RequestParam(required = false) Team team, @RequestParam(defaultValue = "false") boolean unclear,
            @RequestParam(defaultValue = "false") boolean mine, @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page, @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        User user = current.get();
        Set<Status> statuses = switch (status) {
            case "open" -> IncidentService.OPEN;
            case "solved" -> EnumSet.of(Status.RESOLVED, Status.CLOSED);
            default -> EnumSet.allOf(Status.class);
        };
        var reporter = mine || !user.isAgent() ? user.getId() : null;
        Instant now = Instant.now();
        var found = incidents.search(reporter, statuses, team, unclear, q, PageOut.request(page, pageSize));
        return PageOut.of(found, i -> IncidentOut.of(i, service.risk(i, now), now));
    }

    @GetMapping("/{id}")
    public IncidentOut.Detail read(@PathVariable Long id) {
        User user = current.get();
        return detail(user, service.findFor(user, id));
    }

    private IncidentOut.Detail detail(User user, Incident incident) {
        Instant now = Instant.now();
        boolean mine = incident.getReporter().getId().equals(user.getId());
        return new IncidentOut.Detail(IncidentOut.of(incident, service.risk(incident, now), now),
                incident.getDescription(), incident.getSolution(), mine, texts.route(incident.text()).reasons(),
                incident.getEvents().stream().map(IncidentOut.Event::of).toList(),
                user.isAgent() ? service.findSimilar(incident.getMeaning(), incident.getId()) : List.of());
    }

    @PostMapping("/{id}/take")
    public IncidentOut.Detail take(@PathVariable Long id) {
        User agent = current.agent();
        return detail(agent, service.take(agent, id, Instant.now()));
    }

    @PostMapping("/{id}/team")
    public IncidentOut.Detail handOver(@PathVariable Long id, @Valid @RequestBody TeamIn form) {
        User agent = current.agent();
        return detail(agent, service.handOver(agent, id, form.team, Instant.now()));
    }

    @PostMapping("/{id}/wait")
    public IncidentOut.Detail waitForReporter(@PathVariable Long id, @Valid @RequestBody TextIn form) {
        User agent = current.agent();
        return detail(agent, service.waitForReporter(agent, id, form.text, Instant.now()));
    }

    @PostMapping("/{id}/resolve")
    public IncidentOut.Detail resolve(@PathVariable Long id, @Valid @RequestBody TextIn form) {
        User agent = current.agent();
        return detail(agent, service.resolve(agent, id, form.text, Instant.now()));
    }

    @PostMapping("/{id}/confirm")
    public IncidentOut.Detail confirm(@PathVariable Long id, @Valid @RequestBody ConfirmIn form) {
        User user = current.get();
        String text = form.text == null || form.text.isBlank() ? "it does not work" : form.text;
        return detail(user, service.confirm(user, id, form.works, text, Instant.now()));
    }

    @PostMapping("/{id}/comments")
    public IncidentOut.Detail comment(@PathVariable Long id, @Valid @RequestBody TextIn form) {
        User user = current.get();
        return detail(user, service.comment(user, id, form.text, Instant.now()));
    }
}
