import {
  Bell,
  Brain,
  CalendarClock,
  Inbox,
  LayoutDashboard,
  PenLine,
  Radio,
  ScrollText,
  Settings,
  Users,
  type LucideIcon,
} from "lucide-react";

export const roles = ["employee", "agent", "admin"];
export const deskRoles = ["agent", "admin"];

type NavigationItem = {
  to: string;
  label: string;
  icon: LucideIcon;
  roles?: string[];
};

export const navigation: NavigationItem[] = [
  { to: "/app", label: "Overview", icon: LayoutDashboard },
  { to: "/app/new", label: "Report a problem", icon: PenLine },
  { to: "/app/incidents", label: "Incidents", icon: Inbox, roles: deskRoles },
  { to: "/app/outbreaks", label: "Outbreaks", icon: Radio, roles: deskRoles },
  { to: "/app/model", label: "How good is it?", icon: Brain },
  { to: "/app/users", label: "Users", icon: Users, roles: ["admin"] },
  { to: "/app/calendar", label: "Working hours", icon: CalendarClock, roles: ["admin"] },
  { to: "/app/audit", label: "Audit log", icon: ScrollText, roles: ["admin"] },
  { to: "/app/notifications", label: "Notifications", icon: Bell },
  { to: "/app/settings", label: "Settings", icon: Settings },
];
