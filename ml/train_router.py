"""Trains the model that sends a ticket to the right team.

    python ml/train_router.py <all_tickets_processed_improved_v3.csv> <folder with word lists>

Data: 47,837 anonymized tickets of an IT service desk with eight teams ("IT Service Ticket
Classification Dataset" on Kaggle). The word lists of common first names and English words are from
github.com/karolzak/support-tickets-classification (MIT), they keep names out of the model.

The model knows single words and pairs of words ("purchase order"). I also tried the numbers of the
sentence network from test_similar.py: alone 80.6%, together with the words 86.2%. Pairs of words are
better (see the result) and much faster.

The result is a JSON file with one row of numbers per word. The Java application needs no Python.
"""

import json
import sys
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.feature_extraction.text import ENGLISH_STOP_WORDS, CountVectorizer, TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import classification_report, f1_score
from sklearn.model_selection import GroupShuffleSplit

RESOURCES = Path(__file__).parent.parent / "backend/src"
WORD = r"[a-z]{2,}"
SURE = 0.6  # below this a person chooses the team
DECISIVE = 2.6  # and at least one word needs this weight, so it clearly speaks for the team

# Own sentences with the expected answer. A Java test checks that both languages calculate the same.
EXAMPLES = [
    "Laptop does not start since this morning, the screen stays black",
    "Please give Asha access to the finance folder",
    "I need local admin rights to install the driver",
    "Order two new monitors for the design team",
    "My mailbox is full and I cannot send emails",
    "Wrong number of leave days for November",
    "VPN VPN VPN: connection lost!!",
    "zzz qqq",
]


def find_names(folder: Path) -> list[str]:
    """First names that are not normal English words. "Mark" stays."""
    names = pd.read_csv(folder / "CSV_Database_of_First_Names.csv").iloc[:, 0].str.lower()
    words = set((folder / "wordsEn.txt").read_text(errors="ignore").lower().split())
    return sorted(set(names) - words | {"florin", "bucharest"})  # also words, but here a person and a place


def choose_words(texts: pd.Series, names: list[str]) -> list[str]:
    """Words and pairs of words that are in at least 20 tickets, but no names of people and no filler words."""
    found = CountVectorizer(token_pattern=WORD, ngram_range=(1, 2), min_df=20, binary=True).fit(texts)
    # Words like "the" and "not" are rare in this data, because it was cleaned. In real tickets they are not.
    names = set(names) | ENGLISH_STOP_WORDS
    return [entry for entry in found.get_feature_names_out() if not names & set(entry.split())]


def find_decisive(values, weights: np.ndarray, best: np.ndarray) -> np.ndarray:
    """"Something is wrong since today" has no word that speaks for a team, so nobody can be sure."""
    result = np.zeros(len(best), bool)
    for team in range(len(weights)):
        rows = best == team
        result[rows] = (values[rows] > 0).multiply(weights[team]).max(axis=1).toarray().ravel() >= DECISIVE
    return result


def measure(truth: pd.Series, chances: np.ndarray, teams: np.ndarray, decisive: np.ndarray) -> dict:
    answer, sure = teams[chances.argmax(1)], (chances.max(1) >= SURE) & decisive
    right = truth.to_numpy() == answer
    report = classification_report(truth, answer, output_dict=True, zero_division=0)
    return {
        "tickets": len(truth),
        "accuracy": round(float(right.mean()), 4),
        "macro_f1": round(float(f1_score(truth, answer, average="macro")), 4),
        "sure": round(float(sure.mean()), 4),
        "accuracy_when_sure": round(float(right[sure].mean()), 4),
        "teams": {
            team: {
                "tickets": int(report[team]["support"]),
                "precision": round(report[team]["precision"], 4),
                "recall": round(report[team]["recall"], 4),
            }
            for team in teams
        },
    }


def main() -> None:
    data = pd.read_csv(sys.argv[1]).drop_duplicates("Document")
    texts, teams = data["Document"], data["Topic_group"]
    # Answers to a ticket start with the same words. A group is only in one part.
    groups = texts.str.split().str[:4].str.join(" ")
    split = GroupShuffleSplit(1, test_size=0.2, random_state=1)
    train, test = next(split.split(texts, groups=groups))

    vocabulary = choose_words(texts.iloc[train], find_names(Path(sys.argv[2])))
    words = TfidfVectorizer(token_pattern=WORD, ngram_range=(1, 2), vocabulary=vocabulary, sublinear_tf=True)
    model = LogisticRegression(alpha=0.25, max_iter=400)
    model.fit(words.fit_transform(texts.iloc[train]), teams.iloc[train])
    values = words.transform(texts.iloc[test]).tocsr()
    chances = model.predict_proba(values)
    decisive = find_decisive(values, model.coef_, chances.argmax(1))
    result = measure(teams.iloc[test], chances, model.classes_, decisive)
    print(json.dumps(result, indent=1))

    data = {
        "teams": model.classes_.tolist(),
        "sure": SURE,
        "decisive": DECISIVE,
        "start": model.intercept_.round(5).tolist(),
        "words": {
            word: [round(float(words.idf_[i]), 4), *model.coef_[:, i].round(4).tolist()]
            for i, word in enumerate(vocabulary)
        },
        "training": len(train),
        "test": result,
    }
    (RESOURCES / "main/resources/ml/router.json").write_text(json.dumps(data, separators=(",", ":")))
    chances = model.predict_proba(words.transform(EXAMPLES)).round(4).tolist()
    examples = [{"text": t, "chances": c} for t, c in zip(EXAMPLES, chances, strict=True)]
    (RESOURCES / "test/resources/router-examples.json").write_text(json.dumps(examples, indent=1))
    for example in examples:
        best = int(np.argmax(example["chances"]))
        print(round(max(example["chances"]), 2), model.classes_[best], "|", example["text"])
    print(len(vocabulary), "words and pairs of words")


if __name__ == "__main__":
    main()
