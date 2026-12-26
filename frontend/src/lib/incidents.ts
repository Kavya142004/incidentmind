import type { Tone } from "../components/ui";

export const teams = {
  HARDWARE: "Hardware",
  ACCESS: "Access",
  ADMIN_RIGHTS: "Administrative rights",
  STORAGE: "Storage",
  PURCHASE: "Purchase",
  HR_SUPPORT: "HR Support",
  INTERNAL_PROJECT: "Internal Project",
  MISCELLANEOUS: "Miscellaneous",
};
export type Team = keyof typeof teams;
export type Status = "NEW" | "ACTIVE" | "WAITING" | "RESOLVED" | "CLOSED";
export type Risk = "LOW" | "MEDIUM" | "HIGH";

export type Incident = {
  id: number;
  title: string;
  team: Team | null; // null: a person has to choose
  suggested_team: Team;
  certainty: number;
  priority: number;
  status: Status;
  reporter: string;
  assignee: string | null;
  outbreak_id: number | null;
  created_at: string;
  due_at: string;
  resolved_at: string | null;
  late: boolean;
  risk: Risk | null;
};
export type Similar = {
  id: number;
  title: string;
  solution: string;
  similarity: number;
};
export type Answer = {
  team: Team;
  certainty: number;
  sure: boolean;
  reasons: string[];
};
export type Suggestion = { answer: Answer; similar: Similar[] };
export type TimelineEvent = {
  id: number;
  author: string | null;
  comment: boolean;
  text: string;
  created_at: string;
};
export type IncidentDetail = {
  incident: Incident;
  description: string;
  solution: string | null;
  mine: boolean;
  reasons: string[];
  events: TimelineEvent[];
  similar: Similar[];
};
export type Outbreak = {
  id: number;
  title: string;
  created_at: string;
  resolved_at: string | null;
  incidents: {
    id: number;
    title: string;
    reporter: string;
    status: Status;
    created_at: string;
  }[];
};

export const statuses: Record<Status, { label: string; tone: Tone }> = {
  NEW: { label: "New", tone: "accent" },
  ACTIVE: { label: "In work", tone: "neutral" },
  WAITING: { label: "Waits for an answer", tone: "warning" },
  RESOLVED: { label: "Solved", tone: "success" },
  CLOSED: { label: "Closed", tone: "success" },
};
export const priorities = ["", "Critical", "High", "Normal", "Low"];
export const isOpen = (status: Status) => status !== "RESOLVED" && status !== "CLOSED";

export const percent = (value: number, digits = 0) => `${(value * 100).toFixed(digits)}%`;

/** Minutes as "25 min", "3 h" or "4 days" */
function span(minutes: number) {
  if (minutes < 60) return `${Math.max(Math.round(minutes), 1)} min`;
  if (minutes < 48 * 60) return `${Math.round(minutes / 60)} h`;
  return `${Math.round(minutes / 60 / 24)} days`;
}

/** The deadline in words, with a warning from the model when it will probably be missed. */
export function deadline(incident: Incident, now = Date.now()): { text: string; tone: Tone } {
  const end = incident.resolved_at ? new Date(incident.resolved_at).getTime() : now;
  const minutes = (new Date(incident.due_at).getTime() - end) / 60_000;
  if (incident.resolved_at) {
    return incident.late
      ? { text: `Solved ${span(-minutes)} too late`, tone: "serious" }
      : { text: "Solved in time", tone: "success" };
  }
  if (incident.late) return { text: `${span(-minutes)} late`, tone: "danger" };
  if (incident.risk === "HIGH")
    return {
      text: `${span(minutes)} left, will probably be late`,
      tone: "serious",
    };
  if (incident.risk === "MEDIUM")
    return { text: `${span(minutes)} left, could be late`, tone: "warning" };
  return { text: `${span(minutes)} left`, tone: "neutral" };
}
