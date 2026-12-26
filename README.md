# IncidentMind: Intelligent IT Incident Management

IncidentMind is a service desk for IT problems. It reads each ticket, sends it to the right team, shows what helped
last time, finds out when many people have the same problem, and warns before a deadline is missed.

![Start page with the live model](docs/screenshots/start.png)

| Overview of the service desk | An incident | Report a problem with old solutions |
| --- | --- | --- |
| ![Overview of the service desk](docs/screenshots/overview.png) | ![An incident](docs/screenshots/incident.png) | ![Report a problem with old solutions](docs/screenshots/report.png) |

## Features

- **Right team at once:** a model reads title and text and chooses one of eight teams. It also shows the words that decided.
- **Honest when unsure:** below 60% certainty, or without one word that clearly speaks for a team, a person chooses.
- **Solved before, also in other words:** a small transformer finds "Printing gives blank sheets" when the old ticket says "the printer prints empty pages". The old solution is shown already while somebody writes.
- **Outbreaks:** three or more people with the same problem within one hour become one group, even with different words, and one solution closes all.
- **Fair deadlines:** normal incidents count only working hours (Monday to Friday, without holidays), urgent ones count day and night. While the reporter has to answer, the clock stands still.
- **Live:** new incidents, answers and solutions appear in all open browsers at once (server-sent events), without a reload.
- **Late before it is late:** a second model warns when an incident will probably miss its deadline, and those come first.
- **Clear steps:** new, in work, waiting for an answer, solved, closed by the reporter or opened again. Every step is in the history.
- **Easy priority:** two questions (who has the problem, can you still work) instead of a number that everybody sets to "critical".
- Live try-out on the start page, roles for employees, agents and administrators, notifications, audit log, dark theme, layouts for phone, tablet, laptop and large screens. Installable as an app, with HTTPS in the home network and a QR code.
- **API page:** Swagger UI at `/api-docs`, made from the controllers.

## Machine learning results

**1. Which team?** Logistic regression on TF-IDF values of 7,573 words and pairs of words, trained with 37,988 real tickets.

| Test with 9,849 other tickets | Result |
| --- | --- |
| Right team | **86.2%** (macro F1 0.87) |
| Right team when the model is sure | **92.8%** |
| Not sure, a person chooses | 18.8% |

Tickets with the same words are only in one part, so the test is fair. I also tried the 384 numbers of the sentence network for this
task: alone 80.6%, together with the words 86.2%. That is not better than pairs of words, so the simple model stays.

**2. Will it be late?** Gradient boosting with 100 small trees, trained with 71,953 moments in the life of
incidents of a real company and tested with its 5,776 newest incidents.

| Warning in the app | Share of all moments | Really late |
| --- | --- | --- |
| Will probably be late | 26% | **86%** |
| Could be late | 37% | 41% |
| No warning | 36% | 15% |

ROC AUC is 0.84, and 0.80 when the incident is only four hours old.

Version 2 knows three more facts: working hours until now, number of updates, and how often this team was late before. The ROC AUC
of version 1 was 0.80 (0.75 after four hours).

**3. Who had this problem before?** The transformer all-MiniLM-L6-v2 (23 MB, 8 bit) runs with ONNX Runtime inside Java and turns each
text into 384 numbers. I did not train it. Test with 186 questions from AskUbuntu, where people marked which of 20 similar
questions are really the same problem:

| Method | First suggestion is right | Average precision |
| --- | --- | --- |
| Same words (TF-IDF, version 1) | 59.1% | 0.57 |
| Same meaning (version 2) | **68.3%** | **0.71** |

All 20 candidates share words with the question, so this test is harder than daily work.

**Python trains, Java answers.** The training writes the first two models as JSON files with numbers. `TextModel.java` and
`DeadlineModel.java` calculate the answers in a few lines. `WordPiece.java` cuts a text into pieces for the transformer. There is no
Python on the server, and tests compare the numbers of all three models in both languages.

**Limits:** the two data sets come from other companies. The tickets of a new company use other words, and its deadlines are
different, so the models should be trained again with its own tickets after some months.

## Technology

| Part | Used |
| --- | --- |
| Frontend | React 19, TypeScript, Tailwind CSS, TanStack Query, Vite |
| Backend | Java 21, Spring Boot 4, Spring Security, Hibernate (JPA), Flyway |
| Database | MySQL 8.4 |
| Machine learning | scikit-learn, Pandas, NumPy (training), plain Java and ONNX Runtime with a MiniLM transformer (prediction) |
| Testing | JUnit and MockMvc with a real MySQL, Vitest, Playwright |
| Delivery | Docker, Docker Compose, GitHub Actions |

## Architecture

```mermaid
flowchart LR
  B[React] --> C[Spring controllers]
  C --> S[IncidentService]
  S --> T[TextModel: team]
  S --> E[SentenceModel: similar texts]
  S --> L[DeadlineModel: risk]
  S --> W[Working hours and holidays]
  S -->|after the commit| V[LiveUpdates]
  V -->|server-sent events| B
  S --> H[Hibernate entities]
  H --> D[(MySQL)]
  F[Flyway] --> D
  P[Python training] -->|router.json, deadline.json| T
  P --> L
```

Controllers check the input and the person, `IncidentService` has the rules, and the `Incident` class protects its own
state. Two models are small JSON files, the third is an ONNX file. Java loads them at the start. After a change is saved, `LiveUpdates` tells
the browsers of the service desk and of the reporter.

## Database

```mermaid
erDiagram
  USERS ||--o{ INCIDENTS : reports
  USERS |o--o{ INCIDENTS : "works on"
  INCIDENTS ||--o{ INCIDENT_EVENTS : has
  USERS |o--o{ INCIDENT_EVENTS : writes
  OUTBREAKS |o--o{ INCIDENTS : groups
  HOLIDAYS
  USERS ||--o{ NOTIFICATIONS : receives
  USERS ||--o{ REFRESH_TOKENS : has
  USERS ||--o{ AUDIT_LOGS : causes
```

## Run it

### With Docker (easiest)

```bash
cp .env.example .env
```

Fill in `JWT_SECRET`, `MYSQL_PASSWORD` and `DEMO_PASSWORD` in `.env`, then:

```bash
docker compose up --build -d
```

```bash
docker compose run --rm app --seed
```

Open http://localhost:8000. Demo accounts: `employee@example.com` and `agent@example.com` and `admin@example.com`.

### On a phone, tablet or another computer

1. Connect both devices to the same Wi-Fi and open **Settings** in the app.
2. Type the IP address of the computer (Windows: `ipconfig`, Linux: `hostname -I`) and scan the QR code with the phone.
3. The phone opens `https://<IP address>:8410`. The first time it warns about the certificate, because the
   computer made it itself: choose "Advanced" and continue.

The layout changes with the screen: a bar at the bottom on phones, a menu button on tablets, a fixed menu on laptops.
"Add to Home Screen" puts the app on the phone. A real installation with an offline copy needs a trusted certificate,
so it works on `localhost` and after a deployment. A browser test opens every page in five sizes, from 360 to 1920 pixels.
If the phone finds no page, allow port 8410 in the firewall of the computer.

### Without Docker

You need Java 21, Maven, Node 22 and MySQL 8. The tables are made at the first start.

```bash
cd backend && mvn package -DskipTests
```

```bash
export DB_PASSWORD=your-mysql-password JWT_SECRET=$(openssl rand -base64 48)
```

```bash
java -jar target/incidentmind.jar --seed && java -jar target/incidentmind.jar
```

In a second terminal:

```bash
cd frontend && npm install && npm run dev
```

Open http://localhost:5173.

### Environment variables

| Name | Needed | Meaning |
| --- | --- | --- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` | no | MySQL address (127.0.0.1, 3306, project name, root) |
| `DB_PASSWORD` | yes | MySQL password |
| `JWT_SECRET` | yes | At least 32 random characters |
| `PRODUCTION` | no | `true` turns on secure cookies (needs HTTPS) |
| `DEMO_PASSWORD` | no | Password for the demo accounts |
| `WORK_ZONE`, `WORK_START`, `WORK_END` | no | Working hours for deadlines (Asia/Kolkata, 09:00, 18:00) |
| `ORT_DISABLE_TELEMETRY` | no | Set it to 1 when you start without Docker. ONNX Runtime sends usage data to Microsoft by default |

## Tests

```bash
cd backend && DB_PASSWORD=mysql mvn verify
```

```bash
cd frontend && npm test
```

```bash
cd frontend && BASE_URL=http://localhost:8000 DEMO_PASSWORD=your-demo-password npm run e2e
```

The Java tests need a MySQL server on 127.0.0.1:3306 with the user `root`. See [DEVELOPMENT_PROGRESS.md](DEVELOPMENT_PROGRESS.md) for the last results.

## API

Main routes (all start with `/api/v1`):

| Method and path | What |
| --- | --- |
| `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` | Sessions |
| `POST /try` | The model on the start page (no account needed) |
| `POST /incidents/suggest` | Team and old solutions while somebody writes |
| `GET, POST /incidents` | List (own or all) and report |
| `GET /incidents/{id}` | Everything about one incident |
| `POST /incidents/{id}/take`, `/team`, `/wait`, `/resolve` | Steps of the service desk (agent) |
| `POST /incidents/{id}/comments`, `/confirm` | Comment, close or open again |
| `GET /outbreaks`, `POST /outbreaks/{id}/resolve` | Outbreaks (agent) |
| `GET /dashboard`, `GET /model-card` | Overview (agent) and test results |
| `GET /calendar`, `POST, DELETE /calendar/holidays` | Working hours, holidays (admin) |
| `GET /live` | Changes as server-sent events |
| `/api-docs`, `/v3/api-docs` | Swagger page and OpenAPI description |
| `/admin/users`, `/admin/audit` | Administration |

## Train the model again

The trained models are in `backend/src/main/resources/ml`. To train again, install `pandas` and `scikit-learn`, download the
data sets (addresses are at the top of both files) and run:

```bash
python ml/train_router.py all_tickets_processed_improved_v3.csv wordlists/
```

```bash
python ml/train_deadline.py incident_event_log.csv
```

The test of the sentence network needs also `tokenizers` and `onnxruntime`:

```bash
python ml/test_similar.py askubuntu/ tokenizer.json
```

## Deploy and publish

See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) and [docs/GITHUB.md](docs/GITHUB.md). More about the
decisions is in [docs/PROJECT_PLAN.md](docs/PROJECT_PLAN.md).

## License

MIT for the code. Deadline model: "Incident management process enriched event log" by Amaral, Fantinato and Peres, UCI Machine
Learning Repository, CC BY 4.0 (doi.org/10.24432/C57S4H). Team model: "IT Service Ticket Classification Dataset" (Kaggle). I could not
find a clear licence for that data set, so its texts are **not** in this repository, only the trained weights. Check the licence before
you use the model for more than learning. Word lists: karolzak/support-tickets-classification, MIT. All demo tickets are my own.
Sentence network: all-MiniLM-L6-v2, Apache 2.0. Its test uses the AskUbuntu questions of Lei et al. (github.com/taolei87/askubuntu),
which are not in this repository.
