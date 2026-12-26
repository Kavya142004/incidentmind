import { Link } from "react-router-dom";
import { Brand } from "../components/Brand";
import { TryIt } from "../components/TryIt";
import { buttonClass, cx } from "../components/ui";
import { useAuth } from "../lib/auth";

export function LandingPage() {
  const { user } = useAuth();
  return (
    <div className="min-h-dvh bg-surface">
      <div className="bg-[#fbd3e1] text-[#3f1026]">
        <header className="mx-auto flex max-w-6xl items-center justify-between gap-3 px-5 py-5">
          <Brand />
          <Link
            to={user ? "/app" : "/login"}
            className="rounded-control px-4 py-2 font-semibold hover:bg-[#f4bcd1]"
          >
            {user ? "Open the service desk" : "Sign in"}
          </Link>
        </header>
        <section className="mx-auto max-w-6xl px-5 pt-6 pb-16">
          <h1 className="max-w-3xl text-5xl leading-[1.04] font-extrabold tracking-tight sm:text-6xl">
            Every IT problem lands on the right desk.
          </h1>
          <p className="mt-5 mb-10 max-w-xl text-xl">
            IncidentMind reads each ticket, chooses the team and warns the service desk before a
            deadline is missed. Try it with your own words:
          </p>
          <TryIt />
        </section>
      </div>
      <main className="mx-auto max-w-6xl px-5 py-20">
        <div className="grid gap-x-16 gap-y-14 md:grid-cols-[1.35fr_1fr]">
          <section>
            <h2 className="text-4xl leading-tight font-bold">
              Four people, one broken network: one incident to solve
            </h2>
            <p className="mt-4 max-w-prose text-lg">
              When three or more people report the same problem within an hour, IncidentMind groups
              the tickets and tells the service desk. One solution then closes all of them, and
              everybody gets the answer.
            </p>
            <Link
              to={user ? "/app/new" : "/register"}
              className={cx(buttonClass(), "mt-7 h-12 px-6 text-base")}
            >
              Report a problem
            </Link>
          </section>
          <div className="space-y-10">
            <section>
              <h2 className="text-2xl font-bold">Solved before</h2>
              <p className="mt-2">
                While you describe the problem you already see what helped others. Agents see the
                same solutions next to the ticket.
              </p>
            </section>
            <section>
              <h2 className="text-2xl font-bold">Late before it is late</h2>
              <p className="mt-2">
                A second model learned from 24,918 incidents of a real company which ones miss their
                deadline. Those come first in the list.
              </p>
            </section>
          </div>
        </div>
        <footer className="mt-20 max-w-prose space-y-2 border-t border-line pt-8 text-sm text-muted">
          <p>
            A student project. The deadline model was trained with the “Incident management process
            enriched event log” by Amaral, Fantinato and Peres (UCI, CC BY 4.0), the team model with
            the public “IT Service Ticket Classification Dataset”.
          </p>
        </footer>
      </main>
    </div>
  );
}
