import { Link, Route, Routes } from "react-router-dom";
import { AppLayout, RequireRole } from "./components/AppLayout";
import { buttonClass, EmptyState } from "./components/ui";
import { AdminUsersPage, AuditPage } from "./pages/AdminPages";
import { deskRoles } from "./navigation";
import { LoginPage, RegisterPage } from "./pages/AuthPages";
import { CalendarPage } from "./pages/CalendarPage";
import { DashboardPage } from "./pages/DashboardPage";
import { IncidentPage } from "./pages/IncidentPage";
import { IncidentsPage } from "./pages/IncidentsPage";
import { LandingPage } from "./pages/LandingPage";
import { ModelPage } from "./pages/ModelPage";
import { NewIncidentPage } from "./pages/NewIncidentPage";
import { OutbreaksPage } from "./pages/OutbreaksPage";
import { NotificationsPage } from "./pages/NotificationsPage";
import { SettingsPage } from "./pages/SettingsPage";

export function App() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/app" element={<AppLayout />}>
        <Route index element={<DashboardPage />} />
        <Route path="new" element={<NewIncidentPage />} />
        <Route element={<RequireRole roles={deskRoles} />}>
          <Route path="incidents" element={<IncidentsPage />} />
          <Route path="outbreaks" element={<OutbreaksPage />} />
        </Route>
        <Route path="incidents/:id" element={<IncidentPage />} />
        <Route path="model" element={<ModelPage />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="settings" element={<SettingsPage />} />
        <Route element={<RequireRole roles={["admin"]} />}>
          <Route path="users" element={<AdminUsersPage />} />
          <Route path="calendar" element={<CalendarPage />} />
          <Route path="audit" element={<AuditPage />} />
        </Route>
      </Route>
      <Route
        path="*"
        element={
          <EmptyState
            title="Page not found"
            action={
              <Link to="/" className={buttonClass()}>
                Go to the start page
              </Link>
            }
          >
            The address may be wrong or the page was moved.
          </EmptyState>
        }
      />
    </Routes>
  );
}
