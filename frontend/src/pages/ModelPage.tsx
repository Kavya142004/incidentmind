import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { Card, PageHeader, QueryState } from "../components/ui";
import { api } from "../lib/api";
import { formatNumber } from "../lib/format";
import { percent } from "../lib/incidents";

type Level = { share: number; late: number };
type Similar = { first_is_right: number; average_precision: number };
type ModelCard = {
  router: {
    training: number;
    words: number;
    sure: number;
    test: {
      tickets: number;
      accuracy: number;
      macro_f1: number;
      sure: number;
      accuracy_when_sure: number;
      teams: Record<string, { tickets: number; precision: number; recall: number }>;
    };
  };
  deadline: {
    training: number;
    trees: number;
    test: {
      incidents: number;
      auc: number;
      auc_after_4_hours: number;
      levels: { low: Level; medium: Level; high: Level };
    };
  };
  similar: {
    questions: number;
    same_words: Similar;
    same_meaning: Similar & { found_above_limit: number };
  };
};

function Result({ value, children }: { value: string; children: ReactNode }) {
  return (
    <div className="flex items-baseline gap-4 border-t border-line py-3">
      <b className="w-20 shrink-0 text-3xl tabular-nums">{value}</b>
      <span>{children}</span>
    </div>
  );
}

export function ModelPage() {
  const card = useQuery({
    queryKey: ["model-card"],
    queryFn: () => api.get<ModelCard>("/model-card"),
    staleTime: Infinity,
  });
  return (
    <>
      <PageHeader
        title="How good is it?"
        subtitle="Measured with tickets and questions that the models never saw in training."
      />
      <QueryState query={card}>
        {({ router, deadline, similar }) => (
          <div className="grid items-start gap-5 lg:grid-cols-2 *:min-w-0">
            <Card title="Which team?">
              <Result value={percent(router.test.accuracy)}>
                of {formatNumber(router.test.tickets)} test tickets went to the right team
              </Result>
              <Result value={percent(router.test.accuracy_when_sure)}>
                are right when the model is at least {percent(router.sure)} sure and one word
                clearly speaks for the team
              </Result>
              <Result value={percent(1 - router.test.sure)}>
                are not sure enough, a person chooses the team
              </Result>
              <table className="mt-4 w-full text-left">
                <thead className="text-sm text-muted">
                  <tr>
                    <th className="py-2 font-normal">Team</th>
                    <th className="py-2 text-right font-normal">Found</th>
                    <th className="py-2 text-right font-normal">Right</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-line border-y border-line tabular-nums">
                  {Object.entries(router.test.teams).map(([name, test]) => (
                    <tr key={name}>
                      <td className="py-2">{name}</td>
                      <td className="text-right">{percent(test.recall)}</td>
                      <td className="text-right">{percent(test.precision)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
              <p className="mt-4 text-sm text-muted">
                Found: how many tickets of the team arrive there. Right: how many of the tickets
                that arrive really belong there. Logistic regression on {formatNumber(router.words)}{" "}
                words and pairs of words, trained with {formatNumber(router.training)} tickets of
                one company. Texts of another company will give weaker results.
              </p>
            </Card>
            <Card title="Will it be late?">
              <Result value={percent(deadline.test.levels.high.late)}>
                of the incidents with “will probably be late” really missed the deadline
              </Result>
              <Result value={percent(deadline.test.levels.medium.late)}>
                of the incidents with “could be late”
              </Result>
              <Result value={percent(deadline.test.levels.low.late)}>
                of the incidents without a warning
              </Result>
              <Result value={deadline.test.auc.toFixed(2)}>
                ROC AUC, 1 is perfect and 0.5 is guessing (
                {deadline.test.auc_after_4_hours.toFixed(2)} in the first four hours)
              </Result>
              <p className="mt-4 text-sm text-muted">
                {deadline.trees} small decision trees, trained with the log of a real company and
                tested on its {formatNumber(deadline.test.incidents)} newest incidents. The most
                important facts are the used working hours and how often the team was late before.
                That company had other deadlines than this service desk, so the warning is a hint
                for the order of work, not a promise.
              </p>
            </Card>
            <Card title="Who had this problem before?">
              <Result value={percent(similar.same_meaning.first_is_right)}>
                of the first suggestions are about the same problem
              </Result>
              <Result value={percent(similar.same_words.first_is_right)}>
                would be right when we only compare words, like version 1 of this app
              </Result>
              <Result value={percent(similar.same_meaning.found_above_limit)}>
                of the questions about the same problem are similar enough to be shown
              </Result>
              <p className="mt-4 text-sm text-muted">
                A small transformer (all-MiniLM-L6-v2) turns every text into 384 numbers. We did not
                train it. The test has {similar.questions} questions from AskUbuntu. For each one,
                people marked which of 20 other questions with similar words are really the same
                problem.
              </p>
            </Card>
          </div>
        )}
      </QueryState>
    </>
  );
}
