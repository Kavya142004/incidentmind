import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router-dom";
import { useToast } from "../components/toast";
import {
  Badge,
  Button,
  Card,
  EmptyState,
  PageHeader,
  QueryState,
  Textarea,
} from "../components/ui";
import { api } from "../lib/api";
import { formatDateTime } from "../lib/format";
import { isOpen, statuses, type Outbreak } from "../lib/incidents";

function OutbreakCard({ outbreak }: { outbreak: Outbreak }) {
  const toast = useToast();
  const queries = useQueryClient();
  const [text, setText] = useState("");
  const open = outbreak.incidents.filter((i) => isOpen(i.status)).length;
  const solve = useMutation({
    mutationFn: () =>
      api.post<{ solved: number }>(`/outbreaks/${outbreak.id}/resolve`, {
        text,
      }),
    onSuccess: ({ solved }) => {
      toast.success(`${solved} incidents solved`);
      void queries.invalidateQueries();
    },
    onError: toast.error,
  });
  return (
    <Card
      title={outbreak.title}
      action={
        outbreak.resolved_at ? (
          <Badge tone="success">Solved</Badge>
        ) : (
          <Badge tone="danger">{open} open</Badge>
        )
      }
    >
      <p className="text-muted">Found on {formatDateTime(outbreak.created_at)}</p>
      <ul className="my-4 divide-y divide-line border-y border-line">
        {outbreak.incidents.map((i) => (
          <li
            key={i.id}
            className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1 py-2.5"
          >
            <span className="min-w-52 flex-1">
              <Link to={`/app/incidents/${i.id}`} className="font-semibold hover:underline">
                {i.title}
              </Link>
              <span className="block text-sm text-muted">
                {i.reporter}, {formatDateTime(i.created_at)}
              </span>
            </span>
            <Badge tone={statuses[i.status].tone}>{statuses[i.status].label}</Badge>
          </li>
        ))}
      </ul>
      {!outbreak.resolved_at && (
        <form
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault();
            solve.mutate();
          }}
        >
          <Textarea
            label="Solution for everybody"
            rows={2}
            required
            minLength={3}
            maxLength={2000}
            value={text}
            onChange={(event) => setText(event.target.value)}
          />
          <Button type="submit" loading={solve.isPending}>
            Solve all {open}
          </Button>
        </form>
      )}
    </Card>
  );
}

export function OutbreaksPage() {
  const outbreaks = useQuery({
    queryKey: ["outbreaks"],
    queryFn: () => api.get<Outbreak[]>("/outbreaks"),
    refetchInterval: 30_000,
  });
  return (
    <>
      <PageHeader
        title="Outbreaks"
        subtitle="Three or more people with the same problem within one hour."
      />
      <QueryState query={outbreaks}>
        {(list) =>
          list.length === 0 ? (
            <Card>
              <EmptyState title="No outbreaks">Everybody has a different problem.</EmptyState>
            </Card>
          ) : (
            <div className="max-w-3xl space-y-5">
              {list.map((outbreak) => (
                <OutbreakCard key={outbreak.id} outbreak={outbreak} />
              ))}
            </div>
          )
        }
      </QueryState>
    </>
  );
}
