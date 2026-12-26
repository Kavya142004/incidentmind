package com.incidentmind.ml;

import com.incidentmind.common.RateLimiter;
import com.incidentmind.incident.Team;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** The start page lets visitors try the model without an account. Nothing is saved. */
@RestController
public class TryController {

    record TryIn(@NotBlank @Size(max = 300) String text) {}

    record TryOut(TextModel.Answer answer, Map<Team, Double> chances) {}

    private final TextModel texts;
    private final RateLimiter limiter;

    public TryController(TextModel texts, RateLimiter limiter) {
        this.texts = texts;
        this.limiter = limiter;
    }

    @PostMapping("/api/v1/try")
    public TryOut tryIt(@Valid @RequestBody TryIn form, HttpServletRequest request) {
        limiter.check("try:" + request.getRemoteAddr(), 40);
        double[] chances = texts.chances(texts.read(form.text));
        var perTeam = new EnumMap<Team, Double>(Team.class);
        for (int i = 0; i < chances.length; i++) {
            perTeam.put(Team.of(texts.data().teams().get(i)), chances[i]);
        }
        return new TryOut(texts.route(form.text), perTeam);
    }
}
