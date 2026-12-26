import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { SearchBox } from "../components/DataTable";
import { IncidentRow } from "../components/IncidentRow";
import { Button, Card, EmptyState, PageHeader, QueryState, Select } from "../components/ui";
import { api, query, type Page } from "../lib/api";
import { useFilters } from "../lib/hooks";
import { teams, type Incident } from "../lib/incidents";

export function IncidentsPage() {
  const { get, setFilter } = useFilters();
  const page = Number(get("page")) || 1;
  const team = get("team");
  const params = query({
    status: get("status") || "open",
    team: team === "unclear" ? "" : team,
    unclear: team === "unclear",
    q: get("q"),
    page,
  });
  const incidents = useQuery({
    queryKey: ["incidents", params],
    queryFn: () => api.get<Page<Incident>>(`/incidents${params}`),
    placeholderData: keepPreviousData,
  });

  return (
    <>
      <PageHeader title="Incidents" />
      <Card>
        <div className="mb-4 flex flex-wrap gap-3">
          <SearchBox
            value={get("q")}
            onChange={(value) => setFilter("q", value)}
            placeholder="Search in the titles"
          />
          <Select
            hideLabel
            label="Status"
            value={get("status") || "open"}
            onChange={(event) => setFilter("status", event.target.value)}
            options={[
              { value: "open", label: "Open" },
              { value: "solved", label: "Solved" },
              { value: "all", label: "Open and solved" },
            ]}
          />
          <Select
            hideLabel
            label="Team"
            value={team}
            onChange={(event) => setFilter("team", event.target.value)}
            options={[
              { value: "", label: "All teams" },
              { value: "unclear", label: "Team not clear" },
              ...Object.entries(teams).map(([value, label]) => ({
                value,
                label,
              })),
            ]}
          />
        </div>
        <QueryState query={incidents}>
          {({ items, total, page_size }) =>
            total === 0 ? (
              <EmptyState title="No incidents">Nothing matches this filter.</EmptyState>
            ) : (
              <>
                <ul className="-mx-5 divide-y divide-line border-y border-line">
                  {items.map((incident) => (
                    <li key={incident.id}>
                      <IncidentRow incident={incident} />
                    </li>
                  ))}
                </ul>
                <div className="mt-4 flex min-h-10 items-center justify-between gap-3">
                  <span className="text-muted">{total} incidents</span>
                  {total > page_size && (
                    <span className="flex gap-2">
                      <Button
                        variant="secondary"
                        disabled={page === 1}
                        onClick={() => setFilter("page", String(page - 1))}
                      >
                        Newer
                      </Button>
                      <Button
                        variant="secondary"
                        disabled={page * page_size >= total}
                        onClick={() => setFilter("page", String(page + 1))}
                      >
                        Older
                      </Button>
                    </span>
                  )}
                </div>
              </>
            )
          }
        </QueryState>
      </Card>
    </>
  );
}
