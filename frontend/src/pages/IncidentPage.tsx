import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useParams } from "react-router-dom";
import { useToast } from "../components/toast";
import { Badge, Button, Card, PageHeader, QueryState, Select, Textarea } from "../components/ui";
import { api } from "../lib/api";
import { useUser } from "../lib/auth";
import { formatDateTime } from "../lib/format";
import {
  deadline,
  isOpen,
  percent,
  priorities,
  statuses,
  teams,
  type IncidentDetail,
} from "../lib/incidents";
import { deskRoles } from "../navigation";

function Timeline({ events }: Pick<IncidentDetail, "events">) {
  return (
    <ol className="space-y-4">
      {events.map((event) => (
        <li key={event.id} className={event.comment ? "rounded-card bg-hover px-4 py-3" : "px-4"}>
          <p className="text-sm text-muted">
            <b className="text-ink">{event.author ?? "IncidentMind"}</b>,{" "}
            {formatDateTime(event.created_at)}
          </p>
          <p className={event.comment ? "mt-1 whitespace-pre-line" : ""}>{event.text}</p>
        </li>
      ))}
    </ol>
  );
}

function Detail({ detail }: { detail: IncidentDetail }) {
  const { incident, mine } = detail;
  const toast = useToast();
  const queries = useQueryClient();
  const isDesk = deskRoles.includes(useUser().role);
  const [text, setText] = useState("");
  const open = isOpen(incident.status);
  const due = deadline(incident);

  // All buttons work the same way: send, show the new state and empty the text field
  const act = useMutation({
    mutationFn: ({ step, body }: { step: string; body?: object }) =>
      api.post<IncidentDetail>(`/incidents/${incident.id}/${step}`, body),
    onSuccess: (next) => {
      queries.setQueryData(["incident", String(incident.id)], next);
      void queries.invalidateQueries();
      setText("");
    },
    onError: toast.error,
  });
  const send = (step: string, body?: object) => act.mutate({ step, body });
  const noText = text.trim().length < 3 || act.isPending;

  return (
    <>
      <PageHeader
        title={incident.title}
        subtitle={`#${incident.id}, reported by ${incident.reporter}, ${formatDateTime(incident.created_at)}`}
      >
        <Badge tone={incident.priority <= 2 ? "danger" : "neutral"}>
          Priority: {priorities[incident.priority]}
        </Badge>
        <Badge tone={statuses[incident.status].tone}>{statuses[incident.status].label}</Badge>
        <Badge tone={due.tone}>{due.text}</Badge>
      </PageHeader>
      <div className="grid items-start gap-5 lg:grid-cols-[1.7fr_1fr] *:min-w-0">
        <div className="space-y-5">
          <Card>
            <p className="text-lg whitespace-pre-line">{detail.description}</p>
            {detail.solution && !open && (
              <div className="mt-5 rounded-card bg-success-soft px-4 py-3 text-success-ink">
                <p className="font-bold">Solution</p>
                <p className="whitespace-pre-line">{detail.solution}</p>
              </div>
            )}
          </Card>
          {incident.status !== "CLOSED" && (
            <Card
              title={
                mine && incident.status === "RESOLVED" ? "Does it work again?" : "Your message"
              }
            >
              <Textarea
                label={incident.status === "WAITING" && mine ? "Your answer" : "Message"}
                rows={3}
                maxLength={1900}
                value={text}
                onChange={(event) => setText(event.target.value)}
              />
              <div className="mt-4 flex flex-wrap gap-2">
                {mine && incident.status === "RESOLVED" ? (
                  <>
                    <Button
                      disabled={act.isPending}
                      onClick={() => send("confirm", { works: true })}
                    >
                      Yes, close it
                    </Button>
                    <Button
                      variant="secondary"
                      disabled={noText}
                      title="Write what is still wrong"
                      onClick={() => send("confirm", { works: false, text })}
                    >
                      No, open it again
                    </Button>
                  </>
                ) : (
                  <>
                    {isDesk && open && (
                      <Button disabled={noText} onClick={() => send("resolve", { text })}>
                        Solve with this text
                      </Button>
                    )}
                    <Button
                      variant={isDesk && open ? "secondary" : "primary"}
                      disabled={noText}
                      onClick={() => send("comments", { text })}
                    >
                      Comment
                    </Button>
                    {isDesk && open && !mine && (
                      <Button
                        variant="secondary"
                        disabled={noText}
                        onClick={() => send("wait", { text })}
                      >
                        Ask and wait
                      </Button>
                    )}
                  </>
                )}
              </div>
            </Card>
          )}
          <Card title="History">
            <Timeline events={detail.events} />
          </Card>
        </div>
        <div className="space-y-5">
          <Card title={incident.team ? teams[incident.team] : "Which team?"}>
            <p>
              {!incident.assignee
                ? "Nobody works on it yet."
                : open
                  ? `${incident.assignee} works on it.`
                  : `Solved by ${incident.assignee}.`}
            </p>
            {isDesk && (
              <>
                <p className="mt-2 text-sm text-muted">
                  The model says {teams[incident.suggested_team]} with {percent(incident.certainty)}
                  {detail.reasons.length > 0 && `, because of: ${detail.reasons.join(", ")}`}.
                </p>
                {open && (
                  <div className="mt-4 space-y-4">
                    {!incident.assignee && (
                      <Button disabled={act.isPending} onClick={() => send("take")}>
                        I take it
                      </Button>
                    )}
                    <Select
                      label="Send to another team"
                      value=""
                      disabled={act.isPending}
                      onChange={(event) => send("team", { team: event.target.value })}
                      options={[
                        { value: "", label: "Choose a team" },
                        ...Object.entries(teams)
                          .filter(([value]) => value !== incident.team)
                          .map(([value, label]) => ({ value, label })),
                      ]}
                    />
                  </div>
                )}
              </>
            )}
          </Card>
          {isDesk && detail.similar.length > 0 && (
            <Card title="Solved before">
              <ul className="space-y-5">
                {detail.similar.map((s) => (
                  <li key={s.id} className="border-l-4 border-accent pl-4">
                    <p className="text-sm text-muted">
                      {s.title}, {percent(s.similarity)} similar
                    </p>
                    <p className="mt-1">{s.solution}</p>
                    {open && (
                      <Button
                        small
                        variant="secondary"
                        className="mt-2"
                        onClick={() => setText(s.solution)}
                      >
                        Use this text
                      </Button>
                    )}
                  </li>
                ))}
              </ul>
            </Card>
          )}
        </div>
      </div>
    </>
  );
}

export function IncidentPage() {
  const { id } = useParams();
  const detail = useQuery({
    queryKey: ["incident", id],
    queryFn: () => api.get<IncidentDetail>(`/incidents/${id}`),
    refetchInterval: 30_000,
  });
  return <QueryState query={detail}>{(d) => <Detail key={id} detail={d} />}</QueryState>;
}
