import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { BarList } from "../components/charts";
import { IncidentRow } from "../components/IncidentRow";
import { buttonClass, Card, EmptyState, PageHeader, QueryState, Stat } from "../components/ui";
import { api, type Page } from "../lib/api";
import { useUser } from "../lib/auth";
import { percent, teams, type Incident, type Outbreak, type Team } from "../lib/incidents";
import { deskRoles } from "../navigation";

type Dashboard = {
  open: number;
  unclear: number;
  late: number;
  high_risk: number;
  teams: Partial<Record<Team, number>>;
  solved: number;
  in_time: number | null;
  average_hours: number | null;
  urgent: Incident[];
};

function OutbreakNote() {
  const outbreaks = useQuery({
    queryKey: ["outbreaks"],
    queryFn: () => api.get<Outbreak[]>("/outbreaks"),
    refetchInterval: 30_000,
  });
  return outbreaks.data
    ?.filter((o) => !o.resolved_at)
    .map((o) => (
      <Link
        key={o.id}
        to="/app/outbreaks"
        className="mb-5 flex flex-wrap items-baseline gap-x-3 rounded-card bg-accent px-5 py-3.5 text-on-accent hover:bg-accent-strong"
      >
        <b className="text-lg">{o.incidents.length} people report the same problem</b>
        <span>{o.title}</span>
      </Link>
    ));
}

function DeskOverview() {
  const dashboard = useQuery({
    queryKey: ["dashboard"],
    queryFn: () => api.get<Dashboard>("/dashboard"),
    refetchInterval: 30_000,
  });
  return (
    <>
      <PageHeader title="Overview" />
      <OutbreakNote />
      <QueryState query={dashboard}>
        {(d) => (
          <>
            <div className="mb-5 grid grid-cols-2 gap-4 lg:grid-cols-4">
              <Stat label="Open" value={d.open} note={`${d.late} late`} />
              <Stat label="Will probably be late" value={d.high_risk} note="Not late yet" />
              <Stat
                label="Solved in time"
                value={d.in_time === null ? "-" : percent(d.in_time)}
                note={`${d.solved} solved in 30 days`}
              />
              <Stat
                label="Average time to solve"
                value={d.average_hours === null ? "-" : `${d.average_hours.toFixed(1)} h`}
                note="Last 30 days"
              />
            </div>
            <div className="grid items-start gap-5 lg:grid-cols-[2.2fr_1fr] *:min-w-0">
              <Card title="Do these first">
                {d.urgent.length === 0 ? (
                  <EmptyState title="Nothing is open" />
                ) : (
                  <ul className="-m-5 divide-y divide-line">
                    {d.urgent.map((incident) => (
                      <li key={incident.id}>
                        <IncidentRow incident={incident} />
                      </li>
                    ))}
                  </ul>
                )}
              </Card>
              <Card title="Open for each team">
                <BarList
                  color="var(--accent)"
                  data={Object.entries(d.teams)
                    .map(([team, value]) => ({
                      label: teams[team as Team],
                      value,
                    }))
                    .sort((a, b) => b.value - a.value)}
                />
                {d.unclear > 0 && (
                  <Link
                    to="/app/incidents?team=unclear"
                    className="mt-5 block font-semibold text-accent-ink underline"
                  >
                    {d.unclear} without a team, please choose one
                  </Link>
                )}
              </Card>
            </div>
          </>
        )}
      </QueryState>
    </>
  );
}

function MyIncidents() {
  const user = useUser();
  const incidents = useQuery({
    queryKey: ["incidents", "mine"],
    queryFn: () => api.get<Page<Incident>>("/incidents?status=all&page_size=50"),
  });
  const report = (
    <Link to="/app/new" className={buttonClass()}>
      Report a problem
    </Link>
  );
  return (
    <>
      <PageHeader title={`Hello ${user.full_name.split(" ")[0]}`}>{report}</PageHeader>
      <Card title="Your incidents">
        <QueryState query={incidents}>
          {({ items }) =>
            items.length === 0 ? (
              <EmptyState title="You have not reported anything" action={report} />
            ) : (
              <ul className="-m-5 divide-y divide-line">
                {items.map((incident) => (
                  <li key={incident.id}>
                    <IncidentRow incident={incident} />
                  </li>
                ))}
              </ul>
            )
          }
        </QueryState>
      </Card>
    </>
  );
}

export function DashboardPage() {
  return deskRoles.includes(useUser().role) ? <DeskOverview /> : <MyIncidents />;
}
