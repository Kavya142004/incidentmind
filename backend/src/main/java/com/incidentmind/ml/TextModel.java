package com.incidentmind.ml;

import com.incidentmind.incident.Team;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Reads a ticket: which team should get it, and which words decided?
 *
 * <p>Python trained the model (ml/train_router.py) and wrote one row of numbers per word. Here we only
 * need to count words and to multiply, exactly like TfidfVectorizer and LogisticRegression do.
 */
@Component
public class TextModel {

    /** The file router.json. words: first the idf (rare words count more), then one weight per team. */
    public record Data(List<String> teams, double sure, double decisive, double[] start, Map<String, double[]> words, int training,
            Map<String, Object> test) {}

    /** The best team, how sure the model is, and the words that decided. */
    public record Answer(Team team, double certainty, boolean sure, List<String> reasons) {}

    private static final Pattern WORD = Pattern.compile("[a-z]{2,}");
    private final Data data;

    public TextModel(ObjectMapper json) throws IOException {
        try (var file = new ClassPathResource("ml/router.json").getInputStream()) {
            data = json.readValue(file, Data.class);
        }
    }

    public Data data() {
        return data;
    }

    /** TF-IDF: every known word or pair of words gets a number, and all numbers together have the length 1. */
    public Map<String, Double> read(String text) {
        var counts = new HashMap<String, Integer>();
        var words = WORD.matcher(text.toLowerCase()).results().map(MatchResult::group).toList();
        for (int i = 0; i < words.size(); i++) {
            count(words.get(i), counts);
            if (i > 0) {
                count(words.get(i - 1) + " " + words.get(i), counts); // "purchase order" says more than "order"
            }
        }
        var values = new HashMap<String, Double>();
        double sum = 0;
        for (var entry : counts.entrySet()) {
            double value = (1 + Math.log(entry.getValue())) * data.words.get(entry.getKey())[0];
            values.put(entry.getKey(), value);
            sum += value * value;
        }
        double length = Math.sqrt(sum);
        values.replaceAll((word, value) -> value / length);
        return values;
    }

    private void count(String entry, Map<String, Integer> counts) {
        if (data.words.containsKey(entry)) {
            counts.merge(entry, 1, Integer::sum);
        }
    }

    /** One probability per team (softmax of the sums). */
    public double[] chances(Map<String, Double> values) {
        double[] sums = data.start.clone();
        values.forEach((word, value) -> {
            double[] weights = data.words.get(word);
            for (int team = 0; team < sums.length; team++) {
                sums[team] += value * weights[team + 1];
            }
        });
        double max = java.util.Arrays.stream(sums).max().orElseThrow(); // keeps exp() small
        double total = 0;
        for (int team = 0; team < sums.length; team++) {
            sums[team] = Math.exp(sums[team] - max);
            total += sums[team];
        }
        for (int team = 0; team < sums.length; team++) {
            sums[team] /= total;
        }
        return sums;
    }

    public Answer route(String text) {
        var values = read(text);
        double[] chances = chances(values);
        int best = 0;
        for (int team = 1; team < chances.length; team++) {
            best = chances[team] > chances[best] ? team : best;
        }
        int column = best + 1;
        var reasons = new ArrayList<>(values.keySet());
        reasons.removeIf(word -> data.words.get(word)[column] <= 0);
        reasons.sort(Comparator.comparingDouble(word -> -values.get(word) * data.words.get(word)[column]));
        // "Something is wrong since today" has no word that clearly speaks for one team
        boolean decisive = reasons.stream().anyMatch(word -> data.words.get(word)[column] >= data.decisive);
        return new Answer(Team.of(data.teams.get(best)), chances[best], chances[best] >= data.sure && decisive,
                List.copyOf(reasons.subList(0, Math.min(4, reasons.size()))));
    }
}
