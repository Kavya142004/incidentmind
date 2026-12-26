package com.incidentmind.ml;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Cuts a text into the 30,522 pieces that the sentence network knows. A rare word becomes several
 * pieces: "reboots" is "re", "##boots". Every piece has a number.
 */
class WordPiece {

    private static final int MOST_PIECES = 128; // longer texts are cut off
    private static final int LONGEST_WORD = 100;

    private final Map<String, Long> pieces = new HashMap<>();

    WordPiece(InputStream list) throws IOException {
        try (var lines = new BufferedReader(new InputStreamReader(list, StandardCharsets.UTF_8))) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                pieces.put(line, (long) pieces.size());
            }
        }
    }

    long[] read(String text) {
        var numbers = new ArrayList<Long>();
        numbers.add(pieces.get("[CLS]"));
        for (String word : words(text)) {
            numbers.addAll(split(word));
        }
        var cut = numbers.subList(0, Math.min(numbers.size(), MOST_PIECES - 1));
        cut.add(pieces.get("[SEP]"));
        return cut.stream().mapToLong(Long::longValue).toArray();
    }

    /** Small letters without accents. Every punctuation mark is a word of its own. */
    static List<String> words(String text) {
        var result = new StringBuilder();
        Normalizer.normalize(text.toLowerCase(), Normalizer.Form.NFD).codePoints().forEach(letter -> {
            int kind = Character.getType(letter);
            if (kind == Character.NON_SPACING_MARK) {
                return;
            }
            if (isMark(letter, kind)) {
                result.append(' ').appendCodePoint(letter).append(' ');
            } else {
                result.appendCodePoint(letter);
            }
        });
        String clean = result.toString().strip();
        return clean.isEmpty() ? List.of() : List.of(clean.split("[\\s\\p{Z}]+"));
    }

    private static boolean isMark(int letter, int kind) {
        boolean symbol = letter > 32 && letter < 127 && !Character.isLetterOrDigit(letter);
        return symbol || switch (kind) {
            case Character.DASH_PUNCTUATION, Character.START_PUNCTUATION, Character.END_PUNCTUATION,
                    Character.CONNECTOR_PUNCTUATION, Character.OTHER_PUNCTUATION,
                    Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION -> true;
            default -> false;
        };
    }

    /** Always takes the longest piece that is in the list. */
    private List<Long> split(String word) {
        var unknown = List.of(pieces.get("[UNK]"));
        if (word.length() > LONGEST_WORD) {
            return unknown;
        }
        var numbers = new ArrayList<Long>();
        int start = 0;
        while (start < word.length()) {
            int end = word.length();
            String before = start == 0 ? "" : "##";
            while (end > start && !pieces.containsKey(before + word.substring(start, end))) {
                end--;
            }
            if (end == start) {
                return unknown;
            }
            numbers.add(pieces.get(before + word.substring(start, end)));
            start = end;
        }
        return numbers;
    }
}
