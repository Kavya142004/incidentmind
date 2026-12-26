import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, expect, test, vi } from "vitest";
import { IncidentRow } from "../components/IncidentRow";
import { TryIt } from "../components/TryIt";
import { deadline, type Incident } from "../lib/incidents";

const now = new Date("2026-01-10T12:00:00Z").getTime();
const incident: Incident = {
  id: 7,
  title: "Screen stays black",
  team: null,
  suggested_team: "HARDWARE",
  certainty: 0.4,
  priority: 2,
  status: "NEW",
  reporter: "Asha Rao",
  assignee: null,
  outbreak_id: null,
  created_at: "2026-01-10T10:00:00Z",
  due_at: "2026-01-10T18:00:00Z",
  resolved_at: null,
  late: false,
  risk: "LOW",
};

afterEach(() => vi.unstubAllGlobals());

test("deadline in words", () => {
  expect(deadline(incident, now)).toEqual({
    text: "6 h left",
    tone: "neutral",
  });
  expect(deadline({ ...incident, risk: "HIGH" }, now).text).toBe("6 h left, will probably be late");
  const late = {
    ...incident,
    late: true,
    risk: null,
    due_at: "2026-01-10T11:35:00Z",
  };
  expect(deadline(late, now)).toEqual({ text: "25 min late", tone: "danger" });
  const solved = {
    ...incident,
    risk: null,
    resolved_at: "2026-01-10T11:00:00Z",
  };
  expect(deadline(solved, now).text).toBe("Solved in time");
  const tooLate = {
    ...solved,
    late: true,
    resolved_at: "2026-01-14T18:00:00Z",
  };
  expect(deadline(tooLate, now).text).toBe("Solved 4 days too late");
});

test("a row shows that nobody chose a team", () => {
  render(<IncidentRow incident={incident} />, { wrapper: MemoryRouter });
  expect(screen.getByRole("link")).toHaveAttribute("href", "/app/incidents/7");
  expect(screen.getByText(/Team not clear, Asha Rao/)).toBeInTheDocument();
  expect(screen.getByText("High")).toBeInTheDocument();
});

test("the start page shows the answer of the model", async () => {
  const answer = (sure: boolean) =>
    new Response(
      JSON.stringify({
        answer: { team: "HARDWARE", certainty: 0.9, sure, reasons: ["laptop"] },
        chances: { HARDWARE: 0.9 },
      }),
    );
  const fetchMock = vi
    .fn()
    .mockResolvedValueOnce(answer(true))
    .mockResolvedValueOnce(answer(false));
  vi.stubGlobal("fetch", fetchMock);
  render(<TryIt />, {
    wrapper: ({ children }) => (
      <QueryClientProvider client={new QueryClient()}>{children}</QueryClientProvider>
    ),
  });
  expect(await screen.findByText(/because of the words laptop/)).toBeInTheDocument();
  expect(screen.getByText("90%")).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("What is wrong?"), {
    target: { value: "It is broken" },
  });
  expect(await screen.findByText("Not clear enough.")).toBeInTheDocument();
  expect(JSON.parse(fetchMock.mock.calls[1][1].body)).toEqual({
    text: "It is broken",
  });
});
