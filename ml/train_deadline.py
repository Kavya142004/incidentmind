"""Trains the model that says how likely an open incident misses its deadline.

    python ml/train_deadline.py <incident_event_log.csv>

Data: Incident management process enriched event log (Amaral, Fantinato, Peres, UCI, CC BY 4.0,
doi.org/10.24432/C57S4H), 141,712 events of 24,918 incidents of a real company.

Every row is one moment in the life of an incident. The model sees only what was known at this
moment. It learns from the first months and is tested with incidents that were opened later.
"""

import json
import sys
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.ensemble import GradientBoostingClassifier
from sklearn.metrics import roc_auc_score

RESOURCES = Path(__file__).parent.parent / "backend/src"
FEATURES = ["priority", "hours", "handovers", "reopened", "waiting", "assigned", "weekday", "hour",
            "work_hours", "updates", "team_late"]  # fmt: skip
WORK_START, WORK_END = 9, 18  # Monday to Friday
USUAL_WEIGHT = 50  # a team with few incidents gets almost the usual share of late ones
MEDIUM, HIGH = 0.45, 0.75
WAITING = ["Awaiting User Info", "Awaiting Vendor", "Awaiting Problem", "Awaiting Evidence"]


def work_hours(start: pd.Series, end: pd.Series) -> pd.Series:
    """Working time between two moments, like WorkingHours.java."""

    def since_morning(time: pd.Series) -> pd.Series:
        hours = (time.dt.hour + time.dt.minute / 60 - WORK_START).clip(0, WORK_END - WORK_START)
        return hours.where(time.dt.day_of_week < 5, 0)

    first, last = (t.to_numpy().astype("datetime64[D]") for t in (start, end))
    days = np.busday_count(first, last) * (WORK_END - WORK_START)
    return (days + since_morning(end) - since_morning(start)).clip(lower=0)


def read_events(path: str) -> pd.DataFrame:
    log = pd.read_csv(path, na_values="?", low_memory=False)
    opened = pd.to_datetime(log["opened_at"], dayfirst=True)
    now = pd.to_datetime(log["sys_updated_at"], dayfirst=True)
    in_time = log["made_sla"].astype(str).str.upper() == "TRUE"
    at_the_end = in_time.groupby(log["number"]).last()
    events = pd.DataFrame(
        {
            "number": log["number"],
            "opened": opened,
            "priority": log["priority"].str[0].astype(int),
            "hours": (now - opened).dt.total_seconds().clip(lower=0) / 3600,
            "handovers": log["reassignment_count"],
            "reopened": log["reopen_count"],
            "waiting": log["incident_state"].isin(WAITING).astype(int),
            "assigned": log["assigned_to"].notna().astype(int),
            "weekday": now.dt.day_of_week,
            "hour": now.dt.hour,
            "work_hours": work_hours(opened, now),
            "updates": log["sys_mod_count"],
            "team": log["assignment_group"].fillna("none"),
            "late": ~log["number"].map(at_the_end),
        }
    )
    # Only open incidents that are still in time. For the others there is nothing to predict.
    still_open = log["incident_state"].isin(["New", "Active", *WAITING])
    return events[still_open & in_time]


def add_team_late(train: pd.DataFrame, test: pd.DataFrame) -> float:
    """How often was this team late in the training months? Returns the usual share of all teams."""
    usual = train["late"].mean()
    teams = train.groupby("team")["late"].agg(["sum", "size"])
    share = (teams["sum"] + usual * USUAL_WEIGHT) / (teams["size"] + USUAL_WEIGHT)
    for part in (train, test):
        part["team_late"] = part["team"].map(share).fillna(usual)
    return float(usual)


def export(model: GradientBoostingClassifier) -> dict:
    trees = []
    for (tree,) in model.estimators_:
        t = tree.tree_
        trees.append(
            {
                "feature": t.feature.tolist(),
                "limit": t.threshold.round(4).tolist(),
                "left": t.children_left.tolist(),
                "right": t.children_right.tolist(),
                "value": t.value[:, 0, 0].round(5).tolist(),
            }
        )
    share = model.init_.class_prior_[1]
    return {
        "start": round(float(np.log(share / (1 - share))), 5),
        "rate": model.learning_rate,
        "trees": trees,
    }


def main() -> None:
    events = read_events(sys.argv[1])
    opened = events.groupby("number")["opened"].first().sort_values()
    border = opened.iloc[int(0.75 * len(opened))]
    train, test = events[events["opened"] < border].copy(), events[events["opened"] >= border].copy()
    usual = add_team_late(train, test)
    model = GradientBoostingClassifier(
        n_estimators=100, max_depth=3, learning_rate=0.1, subsample=0.5, random_state=1
    )
    model.fit(train[FEATURES], train["late"])

    chances = pd.Series(model.predict_proba(test[FEATURES])[:, 1], index=test.index)
    after = test[test["hours"] > 4].groupby("number").head(1)
    levels = np.select([chances >= HIGH, chances >= MEDIUM], ["high", "medium"], "low")
    result = {
        "events": len(test),
        "incidents": int(test["number"].nunique()),
        "late": round(float(test["late"].mean()), 4),
        "auc": round(float(roc_auc_score(test["late"], chances)), 4),
        "auc_after_4_hours": round(float(roc_auc_score(after["late"], chances[after.index])), 4),
        # How many incidents of each level really missed the deadline?
        "levels": {
            level: {
                "share": round(float((levels == level).mean()), 4),
                "late": round(float(test["late"][levels == level].mean()), 4),
            }
            for level in ("low", "medium", "high")
        },
    }
    print(json.dumps(result, indent=1))
    print(sorted(zip(model.feature_importances_.round(3), FEATURES), reverse=True))
    data = export(model) | {
        "features": FEATURES,
        "medium": MEDIUM,
        "high": HIGH,
        "usual_late": round(usual, 4),
        "usual_weight": USUAL_WEIGHT,
        "training": len(train),
        "test": result,
    }
    (RESOURCES / "main/resources/ml/deadline.json").write_text(json.dumps(data, separators=(",", ":")))
    examples = test.sample(12, random_state=2)[FEATURES].round(4)
    rows = [{"values": [float(v) for v in row], "chance": round(float(c), 4)}
            for row, c in zip(examples.to_numpy(), model.predict_proba(examples)[:, 1], strict=True)]  # fmt: skip
    (RESOURCES / "test/resources/deadline-examples.json").write_text(json.dumps(rows, indent=1))


if __name__ == "__main__":
    main()
