import { useQueryClient } from "@tanstack/react-query";
import { useEffect } from "react";
import { api } from "./api";

const FIRST_PAUSE = 1000; // milliseconds until the next try, doubled after every failure
const LONGEST_PAUSE = 30_000;

/** Reads the lines of a server-sent event stream and reports every message with data. */
export async function readEvents(
  stream: ReadableStream<Uint8Array>,
  onMessage: (data: string) => void,
) {
  const reader = stream.getReader();
  const decoder = new TextDecoder();
  let rest = "";
  while (true) {
    const { done, value } = await reader.read();
    if (done) return;
    const lines = (rest + decoder.decode(value, { stream: true })).split("\n");
    rest = lines.pop()!; // the last line may be only half here
    for (const line of lines) if (line.startsWith("data:")) onMessage(line.slice(5).trim());
  }
}

/**
 * Loads the shown data again when an incident changes. The browser class EventSource cannot send the
 * access token, so fetch is used. After a lost connection it tries again. A hidden tab closes its
 * connection, because a browser allows only six at the same time to one server.
 */
export function useLiveUpdates() {
  const queries = useQueryClient();
  useEffect(() => {
    let stop = new AbortController();
    let first = true;
    const reload = () => {
      for (const key of ["incidents", "incident", "dashboard", "outbreaks", "notifications"])
        void queries.invalidateQueries({ queryKey: [key] });
    };
    async function listen(signal: AbortSignal) {
      let pause = FIRST_PAUSE;
      while (!signal.aborted) {
        try {
          const stream = await api.stream("/live", signal);
          if (!first) reload(); // something may have changed in the meantime
          first = false;
          pause = FIRST_PAUSE;
          await readEvents(stream, reload);
        } catch {
          // no connection, try again below
        }
        await new Promise((resolve) => setTimeout(resolve, pause));
        pause = Math.min(pause * 2, LONGEST_PAUSE);
      }
    }
    function start() {
      stop.abort();
      stop = new AbortController();
      if (!document.hidden) void listen(stop.signal);
    }
    start();
    document.addEventListener("visibilitychange", start);
    return () => {
      document.removeEventListener("visibilitychange", start);
      stop.abort();
    };
  }, [queries]);
}
