import { Link } from "react-router-dom";
import { timeAgo } from "../lib/format";
import { deadline, priorities, statuses, teams, type Incident } from "../lib/incidents";
import { Badge } from "./ui";

/** One incident in a list. */
export function IncidentRow({ incident: i }: { incident: Incident }) {
  const due = deadline(i);
  return (
    <Link
      to={`/app/incidents/${i.id}`}
      className="flex flex-wrap items-center gap-x-4 gap-y-2 px-5 py-3 hover:bg-hover"
    >
      <span className="w-12 shrink-0 font-bold tabular-nums text-muted">#{i.id}</span>
      <span className="min-w-52 flex-1">
        <b className="block">{i.title}</b>
        <span className="text-sm text-muted">
          {i.team ? teams[i.team] : "Team not clear"}, {i.reporter}, {timeAgo(i.created_at)}
          {i.assignee &&
            (i.resolved_at ? `, solved by ${i.assignee}` : `, ${i.assignee} works on it`)}
        </span>
      </span>
      <span className="flex flex-wrap items-center gap-2">
        {i.priority <= 2 && <Badge tone="danger">{priorities[i.priority]}</Badge>}
        {i.status !== "CLOSED" && (
          <Badge tone={statuses[i.status].tone}>{statuses[i.status].label}</Badge>
        )}
        <Badge tone={due.tone}>{due.text}</Badge>
      </span>
    </Link>
  );
}
