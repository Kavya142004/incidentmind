import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { useToast } from "../components/toast";
import { Button, Card, FormError, Input, PageHeader, Select, Textarea } from "../components/ui";
import { api, ApiError } from "../lib/api";
import { useDebounce } from "../lib/hooks";
import { percent, teams, type Incident, type Suggestion } from "../lib/incidents";

const who = [
  { value: "ME", label: "Only me" },
  { value: "TEAM", label: "My team" },
  { value: "COMPANY", label: "Many teams or customers" },
];
const work = [
  { value: "NORMAL", label: "Yes, it is a wish or a small problem" },
  { value: "SLOW", label: "Yes, but slowly" },
  { value: "STOPPED", label: "No, the work stopped" },
];

/** What the application already knows about the text: old solutions and the team. */
function Hints({ text }: { text: string }) {
  const problem = useDebounce(text, 500);
  const { data } = useQuery({
    queryKey: ["suggest", problem],
    queryFn: () => api.post<Suggestion>("/incidents/suggest", { text: problem }),
    enabled: problem.length >= 8,
    placeholderData: (previous) => previous,
  });
  if (!data || problem.length < 8) {
    return <p className="text-muted">Solutions that helped others appear here while you write.</p>;
  }
  return (
    <div className="space-y-5">
      {data.similar.map((s) => (
        <div key={s.id} className="border-l-4 border-accent pl-4">
          <p className="text-sm text-muted">{s.title}</p>
          <p className="mt-1 font-semibold">{s.solution}</p>
        </div>
      ))}
      {data.similar.length === 0 && (
        <p className="text-muted">Nobody had a similar problem before.</p>
      )}
      <p className="border-t border-line pt-4">
        {data.answer.sure ? (
          <>
            Goes to <b>{teams[data.answer.team]}</b> ({percent(data.answer.certainty)} sure)
          </>
        ) : (
          "The team is not clear yet. More details help, or the service desk will choose."
        )}
      </p>
    </div>
  );
}

export function NewIncidentPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const queries = useQueryClient();
  const [form, setForm] = useState({
    title: "",
    description: "",
    who: "ME",
    work: "SLOW",
  });
  const field = (name: keyof typeof form) => ({
    value: form[name],
    onChange: (event: { target: { value: string } }) =>
      setForm({ ...form, [name]: event.target.value }),
  });
  const send = useMutation({
    mutationFn: () => api.post<Incident>("/incidents", form),
    onSuccess: (incident) => {
      toast.success(`Incident #${incident.id} is reported`);
      void queries.invalidateQueries();
      navigate(`/app/incidents/${incident.id}`);
    },
  });
  const errors = send.error instanceof ApiError ? send.error.fields : {};

  return (
    <>
      <PageHeader title="Report a problem" />
      <div className="grid items-start gap-5 lg:grid-cols-[1.5fr_1fr] *:min-w-0">
        <Card>
          <form
            className="space-y-5"
            onSubmit={(event) => {
              event.preventDefault();
              send.mutate();
            }}
          >
            <Input
              label="What is wrong?"
              required
              minLength={5}
              maxLength={160}
              error={errors.title}
              {...field("title")}
            />
            <Textarea
              label="Describe it"
              hint="Since when? What have you tried? Never write a password here."
              rows={6}
              required
              minLength={10}
              maxLength={5000}
              error={errors.description}
              {...field("description")}
            />
            <div className="grid gap-5 sm:grid-cols-2">
              <Select label="Who has the problem?" options={who} {...field("who")} />
              <Select label="Can you still work?" options={work} {...field("work")} />
            </div>
            <FormError>{send.error?.message}</FormError>
            <Button type="submit" loading={send.isPending}>
              Send
            </Button>
          </form>
        </Card>
        <Card title="Does this help?">
          <Hints text={`${form.title} ${form.description}`.trim()} />
        </Card>
      </div>
    </>
  );
}
