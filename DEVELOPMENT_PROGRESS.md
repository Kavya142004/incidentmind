# Development progress

| Phase | Status |
| --- | --- |
| 1 Planning and architecture | Done |
| 2 Frontend | Done |
| 3 Backend | Done |
| 4 Database | Done |
| 5 Machine learning | Done |
| 6 Security and performance | Done |
| 7 Testing | Done |
| 8 Docker | Done. Online deployment: **not done**, needs your hosting account |
| 9 Documentation | Done. Publishing: `docs/GITHUB.md` |
| 10 Resume and interview | Done |

## Last test run

| Tests | Result |
| --- | --- |
| Backend (JUnit, MySQL 8.4) | 34 passed |
| Frontend (Vitest) | 18 passed |
| Browser (Playwright, against the Docker container) | 8 passed |
| Docker image | builds, container is healthy, migrations and seed work |

## Version 2: weak points and what was done

| Weak point | Change | Result |
| --- | --- | --- |
| Similar problems were found only with the same words | MiniLM transformer inside Java with ONNX Runtime and an own tokenizer | first suggestion right 59% to 68%, average precision 0.57 to 0.71 (186 questions) |
| The warning for late incidents was weak in the first hours | Three more facts: working hours, updates, how often the team was late | ROC AUC 0.80 to 0.84, after four hours 0.75 to 0.80 |
| Vague texts got a team with 90% certainty | Pairs of words, no filler words, one word must clearly speak for the team | right when sure 92.0% to 92.8%, all tickets 86.0% to 86.2% |
| Deadlines ran at night and on holidays | Working hours, holidays, and a pause while the reporter has to answer | tests with nights, weekends and a holiday |
| New tickets appeared only after a reload | Live messages with server-sent events | browser test: answer and solution appear without a reload |
| No description of the API for other programs | Swagger page from the controllers | `/api-docs` |
| Only a website for a laptop | Layouts for phone, tablet and large screens, installable app, HTTPS in the home network with QR code | every page tested in five sizes |

## Known limits

- No password reset by email (needs a mail provider).
- The models were trained with tickets of other companies.
- Only English tickets.
- One calendar for the whole company: all teams have the same working hours and holidays.
- The sentence network finds the same topic, sometimes with another cause. In the hard test 56% of the shown questions were not the same problem.
- Live messages work with one server. With several servers they would need a shared channel like Redis.
- No import from email or from tools like Jira.
- The GitHub Actions workflow had not run on GitHub yet when this was written. The linter, the tests and the Docker build were run by hand.

## Next step

Publish to GitHub and deploy (see `docs/GITHUB.md` and `docs/DEPLOYMENT.md`).
