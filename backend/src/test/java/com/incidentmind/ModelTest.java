package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.incidentmind.incident.Team;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.incidentmind.ml.DeadlineModel;
import com.incidentmind.ml.SentenceModel;
import com.incidentmind.ml.TextModel;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;

/** Java has to calculate the same numbers as Python. The examples were written by the training. */
class ModelTest {

    record TextExample(String text, double[] chances) {}

    record SentenceExample(String text, float[] start, @JsonProperty("to_first") double toFirst) {}

    record DeadlineExample(double[] values, double chance) {}

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void textModelIsLikePython() throws Exception {
        var model = new TextModel(json);
        var examples = json.readValue(new ClassPathResource("router-examples.json").getInputStream(), TextExample[].class);
        assertThat(examples).hasSizeGreaterThan(5);
        for (var example : examples) {
            double[] chances = model.chances(model.read(example.text));
            assertThat(chances).as(example.text).containsExactly(example.chances, within(0.002));
        }
    }

    @Test
    void deadlineModelIsLikePython() throws Exception {
        var model = new DeadlineModel(json);
        var examples = json.readValue(new ClassPathResource("deadline-examples.json").getInputStream(), DeadlineExample[].class);
        for (var example : examples) {
            assertThat(model.chance(example.values)).isCloseTo(example.chance, within(0.002));
        }
    }

    @Test
    void sentenceModelIsLikePython() throws Exception {
        var model = new SentenceModel(json);
        var examples = json.readValue(new ClassPathResource("sentence-examples.json").getInputStream(), SentenceExample[].class);
        float[] first = model.read(examples[0].text);
        for (var example : examples) {
            float[] numbers = model.read(example.text);
            for (int i = 0; i < example.start.length; i++) {
                assertThat(numbers[i]).as(example.text).isCloseTo(example.start[i], within(0.002f));
            }
            assertThat(SentenceModel.similarity(numbers, first)).isCloseTo(example.toFirst, within(0.01));
        }
    }

    @Test
    void sameProblemInOtherWords() throws Exception {
        var model = new SentenceModel(json);
        float[] printer = model.read("The printer prints only empty pages");
        assertThat(SentenceModel.similarity(printer, model.read("Printing gives blank sheets"))).isGreaterThan(0.6);
        assertThat(SentenceModel.similarity(printer, model.read("Annual leave is wrong"))).isLessThan(0.3);
        assertThat(model.read("word ".repeat(900))).hasSize(384); // very long texts are cut
    }

    @Test
    void explainsTheTeam() throws Exception {
        var model = new TextModel(json);
        var answer = model.route("The battery of my laptop is broken");
        assertThat(answer.team()).isEqualTo(Team.HARDWARE);
        assertThat(answer.sure()).isTrue();
        assertThat(answer.reasons()).contains("laptop");
        for (String vague : new String[] {"zzz qqq", "Please help me, nothing works like yesterday", "Call me back, it is urgent"}) {
            assertThat(model.route(vague).sure()).as(vague).isFalse();
        }
        assertThat(model.route("").reasons()).isEmpty();
    }
}
