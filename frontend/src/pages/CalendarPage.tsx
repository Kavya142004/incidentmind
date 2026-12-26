import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Trash2 } from "lucide-react";
import { useState } from "react";
import { useToast } from "../components/toast";
import { Button, Card, FormError, Input, PageHeader, QueryState } from "../components/ui";
import { api } from "../lib/api";

type Holiday = { day: string; name: string };
type Calendar = { start: string; end: string; zone: string; holidays: Holiday[] };

const longDate = (day: string) =>
  new Date(`${day}T12:00:00`).toLocaleDateString("en-IN", {
    weekday: "short",
    day: "numeric",
    month: "long",
    year: "numeric",
  });

function NewHoliday({ onSaved }: { onSaved: () => void }) {
  const [form, setForm] = useState({ day: "", name: "" });
  const add = useMutation({
    mutationFn: () => api.post("/calendar/holidays", form),
    onSuccess: () => {
      setForm({ day: "", name: "" });
      onSaved();
    },
  });
  return (
    <form
      className="space-y-3"
      onSubmit={(event) => {
        event.preventDefault();
        add.mutate();
      }}
    >
      <div className="flex flex-wrap items-end gap-3">
        <Input
          label="Day"
          type="date"
          required
          value={form.day}
          onChange={(event) => setForm({ ...form, day: event.target.value })}
        />
        <Input
          label="Name"
          required
          maxLength={80}
          placeholder="Republic Day"
          value={form.name}
          onChange={(event) => setForm({ ...form, name: event.target.value })}
        />
        <Button type="submit" loading={add.isPending}>
          Add holiday
        </Button>
      </div>
      <FormError>{add.error?.message}</FormError>
    </form>
  );
}

export function CalendarPage() {
  const toast = useToast();
  const queries = useQueryClient();
  const refresh = () => queries.invalidateQueries({ queryKey: ["calendar"] });
  const calendar = useQuery({
    queryKey: ["calendar"],
    queryFn: () => api.get<Calendar>("/calendar"),
  });
  const remove = useMutation({
    mutationFn: (day: string) => api.delete(`/calendar/holidays/${day}`),
    onSuccess: refresh,
    onError: toast.error,
  });
  return (
    <>
      <PageHeader
        title="Working hours"
        subtitle="Deadlines of priority 3 and 4 count only the time in which people work. Priority 1 and 2 count day and night."
      />
      <QueryState query={calendar}>
        {({ start, end, zone, holidays }) => (
          <div className="grid items-start gap-5 lg:grid-cols-[1fr_2fr] *:min-w-0">
            <Card title="Every week">
              <p className="text-2xl font-bold tabular-nums">
                {start.slice(0, 5)} to {end.slice(0, 5)}
              </p>
              <p className="mt-1 text-muted">Monday to Friday, time zone {zone}</p>
              <p className="mt-4 text-sm text-muted">
                WORK_START, WORK_END and WORK_ZONE in the settings of the server change these
                values.
              </p>
            </Card>
            <Card title="Holidays">
              <NewHoliday onSaved={refresh} />
              {holidays.length === 0 ? (
                <p className="mt-5 text-muted">No holidays yet.</p>
              ) : (
                <ul className="mt-5 divide-y divide-line border-t border-line">
                  {holidays.map(({ day, name }) => (
                    <li key={day} className="flex items-center gap-3 py-2">
                      <span className="flex-1">
                        <b>{name}</b> <span className="block text-muted">{longDate(day)}</span>
                      </span>
                      <Button
                        small
                        variant="secondary"
                        aria-label={`Delete ${name}`}
                        onClick={() => remove.mutate(day)}
                      >
                        <Trash2 className="size-4" aria-hidden />
                      </Button>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          </div>
        )}
      </QueryState>
    </>
  );
}
