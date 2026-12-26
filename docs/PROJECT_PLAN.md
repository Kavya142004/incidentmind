# Project plan

**Problem.** In many companies tickets lie in the wrong queue for hours, the same question is answered again and again, and twenty tickets about one broken server are solved one by one. Late tickets are noticed when they are already late.

**Solution.** Two small models and clear rules do the routine work: choose the team, find old solutions, group equal problems and sort by risk. People keep the decision.

**Users.** Employees who report a problem, agents of the service desk who solve it, and an administrator who manages accounts and teams.

## Functional requirements

1. Report a problem and see its status.
2. Choose the team automatically, or ask a person when it is not clear.
3. Suggest solutions of similar incidents.
4. Find outbreaks and solve them together.
5. Calculate deadlines with working hours and holidays, stop the clock while waiting, and warn early.
6. Show changes in all open browsers at once.
7. Keep a complete history.

## Non-functional requirements

- The team is chosen in a few milliseconds and a text is compared in about 20, without a GPU or Python.
- Every decision of the model can be explained with words.
- Two agents cannot overwrite each other (version number in the table).
- Security: BCrypt password hashes, short access tokens, rotating refresh cookies, rate limits, audit log. Data of other users answers 404.

## Three models, each for one job

Logistic regression with TF-IDF chooses the team: it is fast, small and explainable, the weight of each word is visible. I compared
it with the sentence network, which was not better for this task. For "is this the same problem in other words?" the network is
clearly better, so it is used only there. It runs on our own server, so no ticket leaves the company.

## Working hours

`WorkingHours` is a small class without a database: add hours to a moment, count hours between two moments. That makes it easy to
test with nights, weekends and holidays. Urgent incidents (priority 1 and 2) use the real clock.

## Server-sent events instead of WebSockets

The server only has to say "incident 7 changed", nothing goes the other way. SSE is a normal HTTP answer that stays open, so the
same token and the same proxy work. The browser then loads the data with a normal request, which checks the rights again.

## Models as JSON

Spring Boot could call a Python service, but that is a second program to run and to secure. Multiplying numbers and walking
through trees is about 40 lines of Java each. The transformer is too big for that, so ONNX Runtime calculates it. Tests compare the results with examples that Python wrote.

## Names stay out of the model

The tickets were anonymous, but I still removed all first names from the words before training. A model file should not
contain people.

## State changes only inside the entity

`Incident` has methods like `take`, `handOver` and `resolve` and no `setStatus`. So no controller can skip a step, and every step
writes its line in the history.

## Similar texts without a search engine

The 384 numbers of each incident are saved in its row (1.5 KB). A new text is compared with the last 2,000 solved incidents in
memory, that is less than a million multiplications. With millions of incidents I would use a vector index.

## Folder structure

```
backend/
  src/main/java/com/incidentmind/
    account/      users, sign in, notifications, audit log
    incident/     incidents, outbreaks, dashboard: entities, repositories, service, controllers
    calendar/     working hours and holidays
    live/         messages for open browsers (server-sent events)
    ml/           TextModel (team), SentenceModel and WordPiece (similar texts), DeadlineModel (risk)
    common/       security, errors, settings, rate limits, React files
    demo/         demo data and administrator from the command line
  src/main/resources/
    db/migration/ tables (Flyway)
    ml/           trained models
  src/test/       tests with a real MySQL
frontend/src/     pages, components, lib, test
frontend/e2e/     browser test
```
