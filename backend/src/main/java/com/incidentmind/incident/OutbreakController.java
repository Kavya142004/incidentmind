package com.incidentmind.incident;

import com.incidentmind.account.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/outbreaks")
public class OutbreakController {

    record SolutionIn(@NotBlank @Size(min = 3, max = 2000) String text) {}

    record Member(Long id, String title, String reporter, Incident.Status status, Instant createdAt) {}

    record OutbreakOut(Long id, String title, Instant createdAt, Instant resolvedAt, List<Member> incidents) {}

    private final OutbreakRepository outbreaks;
    private final IncidentRepository incidents;
    private final IncidentService service;
    private final CurrentUser current;

    public OutbreakController(OutbreakRepository outbreaks, IncidentRepository incidents, IncidentService service,
            CurrentUser current) {
        this.outbreaks = outbreaks;
        this.incidents = incidents;
        this.service = service;
        this.current = current;
    }

    @GetMapping
    public List<OutbreakOut> list() {
        current.agent();
        return outbreaks.findTop20ByOrderByIdDesc().stream().map(o -> {
            var members = incidents.findByOutbreakId(o.getId()).stream()
                    .map(i -> new Member(i.getId(), i.getTitle(), i.getReporter().getFullName(), i.getStatus(), i.getCreatedAt()))
                    .toList();
            return new OutbreakOut(o.getId(), o.getTitle(), o.getCreatedAt(), o.getResolvedAt(), members);
        }).toList();
    }

    @PostMapping("/{id}/resolve")
    public Map<String, Integer> resolve(@PathVariable Long id, @Valid @RequestBody SolutionIn form) {
        return Map.of("solved", service.resolveOutbreak(current.agent(), id, form.text, Instant.now()));
    }
}
