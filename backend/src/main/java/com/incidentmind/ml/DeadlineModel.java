package com.incidentmind.ml;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * How likely does an open incident miss its deadline? A hundred small decision trees (gradient
 * boosting), trained by ml/train_deadline.py with the log of a real company.
 */
@Component
public class DeadlineModel {

    public enum Risk { LOW, MEDIUM, HIGH }

    /** One tree as arrays. feature = -2 marks a leaf. */
    public record Tree(int[] feature, double[] limit, int[] left, int[] right, double[] value) {}

    /** The file deadline.json */
    public record Data(double start, double rate, List<Tree> trees, List<String> features, double medium,
            double high, @JsonProperty("usual_late") double usualLate,
            @JsonProperty("usual_weight") double usualWeight, int training, Map<String, Object> test) {}

    private final Data data;

    public DeadlineModel(ObjectMapper json) throws IOException {
        try (var file = new ClassPathResource("ml/deadline.json").getInputStream()) {
            data = json.readValue(file, Data.class);
        }
    }

    public Data data() {
        return data;
    }

    /**
     * Share of late incidents of a team. A team with few incidents gets almost the usual value, so one late
     * incident of three does not count as 33%.
     */
    public double teamLate(long solved, long late) {
        return (late + data.usualLate * data.usualWeight) / (solved + data.usualWeight);
    }

    /**
     * Values in this order: priority, hours, handovers, reopened, waiting, assigned, weekday, hour, working
     * hours, updates, share of late incidents of the team.
     */
    public double chance(double... values) {
        double sum = data.start;
        for (Tree tree : data.trees) {
            int node = 0;
            while (tree.feature[node] >= 0) {
                boolean goLeft = values[tree.feature[node]] <= tree.limit[node];
                node = goLeft ? tree.left[node] : tree.right[node];
            }
            sum += data.rate * tree.value[node];
        }
        return 1 / (1 + Math.exp(-sum));
    }

    public Risk risk(double chance) {
        return chance >= data.high ? Risk.HIGH : chance >= data.medium ? Risk.MEDIUM : Risk.LOW;
    }
}
