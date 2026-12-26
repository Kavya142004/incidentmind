package com.incidentmind.ml;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import java.io.IOException;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Turns a text into 384 numbers. Texts with the same meaning get similar numbers, also when they use
 * other words: "cannot log in" and "password is not accepted".
 *
 * <p>The network is all-MiniLM-L6-v2 (Apache 2.0), a small transformer. I use the ready weights with 8
 * bits per number. It runs with ONNX Runtime inside of this application, no text leaves the server.
 */
@Component
public class SentenceModel {

    private final WordPiece pieces;
    private final OrtEnvironment runtime = OrtEnvironment.getEnvironment();
    private final OrtSession network;
    private final Map<String, Object> testResults;

    public SentenceModel(ObjectMapper json) throws IOException, OrtException {
        runtime.setTelemetry(false);
        pieces = new WordPiece(new ClassPathResource("ml/pieces.txt").getInputStream());
        testResults = json.readValue(new ClassPathResource("ml/similar.json").getInputStream(), new TypeReference<>() {});
        try (var options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            network = runtime.createSession(new ClassPathResource("ml/sentences.onnx").getContentAsByteArray(), options);
        }
    }

    /** Written by ml/test_similar.py */
    public Map<String, Object> testResults() {
        return testResults;
    }

    /** 384 numbers. Their length as a vector is 1. */
    public float[] read(String text) {
        long[] ids = pieces.read(text);
        long[] ones = new long[ids.length];
        java.util.Arrays.fill(ones, 1);
        try (var input = OnnxTensor.createTensor(runtime, new long[][] {ids});
                var mask = OnnxTensor.createTensor(runtime, new long[][] {ones});
                var types = OnnxTensor.createTensor(runtime, new long[][] {new long[ids.length]});
                var result = network.run(Map.of("input_ids", input, "attention_mask", mask, "token_type_ids", types))) {
            return average(((float[][][]) result.get(0).getValue())[0]);
        } catch (OrtException error) {
            throw new IllegalStateException("The sentence network does not work", error);
        }
    }

    /** The network gives one row per piece. The average of all rows is the meaning of the text. */
    private static float[] average(float[][] rows) {
        float[] sum = new float[rows[0].length];
        for (float[] row : rows) {
            for (int i = 0; i < sum.length; i++) {
                sum[i] += row[i];
            }
        }
        double length = Math.sqrt(similarity(sum, sum));
        for (int i = 0; i < sum.length; i++) {
            sum[i] /= (float) length;
        }
        return sum;
    }

    /** Cosine: 1 is the same meaning, about 0 is something different. */
    public static double similarity(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += a[i] * b[i];
        }
        return sum;
    }
}
