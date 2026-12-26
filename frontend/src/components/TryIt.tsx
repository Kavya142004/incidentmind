import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { api } from "../lib/api";
import { useDebounce } from "../lib/hooks";
import { percent, teams, type Answer, type Team } from "../lib/incidents";
import { cx } from "./ui";

const examples = [
  "My laptop screen stays black since this morning",
  "I still have 9 leave days but the system shows 4",
  "Please give me access to the project repository",
  "Same problem as yesterday",
];

/** A real ticket for the start page: the model answers while the visitor types. */
export function TryIt() {
  const [text, setText] = useState(examples[0]);
  const problem = useDebounce(text.trim(), 350);
  const { data, error } = useQuery({
    queryKey: ["try", problem],
    queryFn: () =>
      api.post<{ answer: Answer; chances: Record<Team, number> }>("/try", {
        text: problem,
      }),
    enabled: problem.length > 0,
    placeholderData: (previous) => previous,
    staleTime: Infinity,
  });
  const answer = data?.answer;

  return (
    <div className="grid items-start gap-x-10 gap-y-6 lg:grid-cols-[1fr_1fr] *:min-w-0">
      <div>
        <div className="ticket-edge bg-white pb-8 text-[#2a1720]">
          <label htmlFor="problem" className="block px-6 pt-6 text-lg font-bold">
            What is wrong?
          </label>
          <textarea
            id="problem"
            rows={3}
            maxLength={300}
            value={text}
            onChange={(event) => setText(event.target.value)}
            className="mt-2 block w-full resize-none border-y border-dashed border-[#e0a9c0] bg-transparent px-6 py-4 text-2xl leading-snug outline-offset-[-2px]"
          />
          <p className="min-h-18 px-6 pt-4" aria-live="polite">
            {error ? (
              error.message
            ) : !answer || !problem ? (
              "Write a problem with your computer or your account."
            ) : answer.sure ? (
              <>
                Goes to <b>{teams[answer.team]}</b>
                {answer.reasons.length > 0 && (
                  <>, because of the words {answer.reasons.join(", ")}</>
                )}
                .
              </>
            ) : (
              <>
                <b>Not clear enough.</b> A person from the service desk reads it and chooses the
                team.
              </>
            )}
          </p>
        </div>
        <p className="mt-4 mb-2 font-bold">Or take one of these</p>
        <ul className="space-y-1">
          {examples.map((example) => (
            <li key={example}>
              <button
                type="button"
                onClick={() => setText(example)}
                className="cursor-pointer py-1 text-left underline decoration-[#a3195b]/40 underline-offset-4 hover:decoration-current"
              >
                {example}
              </button>
            </li>
          ))}
        </ul>
      </div>
      <ul aria-label="Teams of the service desk" className="border-t-2 border-[#7d1f49]/40">
        {(Object.keys(teams) as Team[]).map((team) => {
          const chance = (problem && data?.chances[team]) || 0;
          const chosen = Boolean(problem) && answer?.sure && answer.team === team;
          return (
            <li
              key={team}
              className={cx(
                "relative flex h-12 items-center justify-between border-b-2 border-[#7d1f49]/40 px-4",
                chosen && "font-bold text-white",
              )}
            >
              <span
                aria-hidden
                className={cx(
                  "absolute inset-y-0 left-0 transition-[width] duration-500",
                  chosen ? "bg-[#a3195b]" : "bg-[#efa6c1]",
                )}
                style={{ width: percent(chosen ? 1 : chance) }}
              />
              <span className="relative">{teams[team]}</span>
              <span className="relative tabular-nums">{percent(chance)}</span>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
