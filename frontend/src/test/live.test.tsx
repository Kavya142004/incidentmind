import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { ToastProvider } from "../components/toast";
import { api } from "../lib/api";
import { readEvents, useLiveUpdates } from "../lib/live";
import { CalendarPage } from "../pages/CalendarPage";

afterEach(() => vi.restoreAllMocks());

const stream = (...parts: string[]) =>
  new ReadableStream<Uint8Array<ArrayBuffer>>({
    start(controller) {
      for (const part of parts) controller.enqueue(new TextEncoder().encode(part));
      controller.close();
    },
  });

test("reads messages that arrive in pieces", async () => {
  const messages: string[] = [];
  await readEvents(stream(":hello\n\nda", 'ta: {"id":1}\n', '\ndata: {"id":2}\n\n'), (m) =>
    messages.push(m),
  );
  expect(messages).toEqual(['{"id":1}', '{"id":2}']);
});

test("loads the lists again after a message", async () => {
  vi.spyOn(api, "stream").mockResolvedValue(stream('data: {"id":1}\n\n'));
  const queries = new QueryClient();
  const reload = vi.spyOn(queries, "invalidateQueries");
  function Page() {
    useLiveUpdates();
    return null;
  }
  const { unmount } = render(
    <QueryClientProvider client={queries}>
      <Page />
    </QueryClientProvider>,
  );
  await waitFor(() => expect(reload).toHaveBeenCalledWith({ queryKey: ["dashboard"] }));
  unmount();
});

test("a hidden tab closes the connection", async () => {
  const open = vi
    .spyOn(api, "stream")
    .mockImplementation(
      (_, signal) =>
        new Promise((_, reject) => signal.addEventListener("abort", () => reject(new Error()))),
    );
  function Page() {
    useLiveUpdates();
    return null;
  }
  const { unmount } = render(
    <QueryClientProvider client={new QueryClient()}>
      <Page />
    </QueryClientProvider>,
  );
  const signal = open.mock.lastCall![1];
  const hidden = vi.spyOn(document, "hidden", "get").mockReturnValue(true);
  document.dispatchEvent(new Event("visibilitychange"));
  expect(signal.aborted).toBe(true);
  expect(open).toHaveBeenCalledTimes(1);
  hidden.mockReturnValue(false);
  document.dispatchEvent(new Event("visibilitychange"));
  expect(open).toHaveBeenCalledTimes(2);
  unmount();
  hidden.mockRestore();
});

test("an administrator adds a holiday", async () => {
  vi.spyOn(api, "get").mockResolvedValue({
    start: "09:00:00",
    end: "18:00:00",
    zone: "Asia/Kolkata",
    holidays: [{ day: "2027-01-26", name: "Republic Day" }],
  });
  const post = vi.spyOn(api, "post").mockResolvedValue({});
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ToastProvider>
        <CalendarPage />
      </ToastProvider>
    </QueryClientProvider>,
  );
  expect(await screen.findByText("Republic Day")).toBeInTheDocument();
  expect(screen.getByText("09:00 to 18:00")).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("Day"), { target: { value: "2027-08-15" } });
  fireEvent.change(screen.getByLabelText("Name"), { target: { value: "Independence Day" } });
  fireEvent.click(screen.getByRole("button", { name: "Add holiday" }));
  await waitFor(() =>
    expect(post).toHaveBeenCalledWith("/calendar/holidays", {
      day: "2027-08-15",
      name: "Independence Day",
    }),
  );
});
