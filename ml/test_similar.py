"""How well does the app find "the same problem in other words"?

    python ml/test_similar.py <askubuntu folder> <tokenizer.json of all-MiniLM-L6-v2>

Data: github.com/taolei87/askubuntu (Lei et al. 2016). For each question of the test, people marked
which of 20 other questions are about the same problem. The 20 come from a search with the same words,
so they all look similar and the test is hard. We compare counting words (TF-IDF, version 1 of this
app) with the sentence network. The network was not trained by us, so there is no training part here.
"""

import gzip
import json
import os
import sys
from pathlib import Path

os.environ["ORT_DISABLE_TELEMETRY"] = "1"  # must be set before the import of onnxruntime

import numpy as np
import onnxruntime
from sklearn.feature_extraction.text import TfidfVectorizer
from tokenizers import Tokenizer, Truncation

SOURCE = Path(__file__).parent.parent / "backend/src"
MODEL = SOURCE / "main/resources/ml/sentences.onnx"
WORDS = 100  # of the text, plus the title
HELPFUL = 0.5  # the same number as in IncidentService.java

EXAMPLES = [
    "The printer on floor 2 prints only empty pages",
    "Printing gives blank sheets",
    "My password is not accepted anymore!",
    "I cannot log in to my account",
    "Annual leave is wrong in the timecard",
    "Café-Menü: 3 naïve users & 1 VPN_gateway (v2.0)",
    "zzz",
]


class Sentences:
    def __init__(self, tokenizer: str) -> None:
        raw = Tokenizer.from_file(tokenizer)
        raw.padding, raw.truncation = None, Truncation(max_length=128)
        self.tokenizer = raw.compile()
        self.network = onnxruntime.InferenceSession(MODEL, providers=["CPUExecutionProvider"])

    def read(self, text: str) -> np.ndarray:
        ids = np.array([self.tokenizer.encode(text).ids], dtype=np.int64)
        inputs = {"input_ids": ids, "attention_mask": np.ones_like(ids), "token_type_ids": np.zeros_like(ids)}
        mean = self.network.run(None, inputs)[0][0].mean(axis=0)
        return mean / np.linalg.norm(mean)


def read_questions(folder: Path) -> list[tuple[str, set, list]]:
    rows = [line.rstrip("\n").split("\t") for line in (folder / "test.txt").open()]
    rows = [(question, set(same.split()), others.split()) for question, same, others, _ in rows]
    return [row for row in rows if row[1] & set(row[2])]


def read_texts(folder: Path, needed: set) -> dict[str, str]:
    texts = {}
    with gzip.open(folder / "text_tokenized.txt.gz", "rt", errors="ignore") as lines:
        for line in lines:
            number, title, body = line.rstrip("\n").split("\t")
            if number in needed:
                texts[number] = f"{title}. {' '.join(body.split()[:WORDS])}"
    return texts


def measure(questions: list, vectors: dict) -> dict:
    first, average, found, right = [], [], [], []
    for question, same, others in questions:
        scores = np.array([float(vectors[question] @ vectors[o]) for o in others])
        order = np.argsort(-scores)
        good = np.array([others[i] in same for i in order])
        first.append(good[0])
        average.append((np.cumsum(good) / np.arange(1, len(good) + 1))[good].mean())
        shown = scores[order] >= HELPFUL
        found.append(shown[good].mean())
        right += good[shown].tolist()
    return {
        "first_is_right": round(float(np.mean(first)), 4),
        "average_precision": round(float(np.mean(average)), 4),
        "found_above_limit": round(float(np.mean(found)), 4),
        "right_above_limit": round(float(np.mean(right)), 4),
    }


def main() -> None:
    folder, sentences = Path(sys.argv[1]), Sentences(sys.argv[2])
    questions = read_questions(folder)
    texts = read_texts(folder, {n for question, _, others in questions for n in (question, *others)})
    names = sorted(texts)
    words = TfidfVectorizer(token_pattern=r"[a-z]{2,}", sublinear_tf=True).fit_transform(texts[n] for n in names)
    card = {
        "questions": len(questions),
        "limit": HELPFUL,
        "same_words": measure(questions, dict(zip(names, words.toarray(), strict=True))),
        "same_meaning": measure(questions, {n: sentences.read(texts[n]) for n in names}),
    }
    # The limit is only for the network, word counts have other values
    for key in ("found_above_limit", "right_above_limit"):
        del card["same_words"][key]
    print(json.dumps(card, indent=1))
    (SOURCE / "main/resources/ml/similar.json").write_text(json.dumps(card, indent=1))

    # A Java test checks that both languages get the same numbers
    vectors = [sentences.read(text) for text in EXAMPLES]
    examples = [{"text": t, "start": v[:8].round(5).tolist(), "to_first": round(float(v @ vectors[0]), 4)}
                for t, v in zip(EXAMPLES, vectors, strict=True)]  # fmt: skip
    (SOURCE / "test/resources/sentence-examples.json").write_text(json.dumps(examples, indent=1))
    print(np.round(np.array(vectors) @ np.array(vectors).T, 2))


if __name__ == "__main__":
    main()
