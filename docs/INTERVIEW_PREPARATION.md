# Resume and interview preparation

Read the code before you use this. If you cannot explain a line below in your own words, look at
the file that is named next to it.

## Resume entry

**IncidentMind: Intelligent IT Incident Management** | Java, Spring Boot, Spring Security, Hibernate, MySQL, ONNX Runtime, React, TypeScript, scikit-learn, Docker

- Developed an IT service desk with Spring Boot, Hibernate, MySQL and React that sends tickets to one of eight teams with 86% accuracy (93% when the model is sure) on 9,849 unseen tickets.
- Trained a gradient boosting model on a real incident log that warns before a deadline is missed (86% of its warnings were right), ROC AUC 0.84, with the prediction in plain Java, verified against Python.
- Ran a MiniLM transformer inside Java with ONNX Runtime and my own WordPiece tokenizer to find the same problem in other words (first suggestion right in 68% instead of 59% with word counts), and used it for outbreak detection with live updates, covered by 60 automated tests.

## 60-second explanation

"IncidentMind is a service desk for IT problems. In many companies tickets wait in the wrong queue, and late tickets are noticed
when it is too late. My app reads the text and chooses the team. On almost ten thousand unseen tickets it was right in
86%, and when it is not sure, a person decides. While you write the ticket you already see what helped others, also when they used other words, because a
small transformer runs inside the Java server. When three people report the same problem within an hour, the app makes one group, and
one solution closes all tickets. A second model
warns before a deadline is missed, and deadlines know working hours and holidays. The backend is Spring Boot with Hibernate and MySQL. I trained in Python, but the prediction runs
in Java, and tests check that both give the same numbers."

## Architecture in short

`IncidentController` checks the request, `IncidentService` has the rules, `Incident` protects its state. `TextModel` chooses the team,
`SentenceModel` compares texts, `DeadlineModel` calculates the risk, `CalendarService` knows the working hours. Flyway makes the tables, Spring Security checks the token.

## 20 questions and answers

1. **What is TF-IDF?** A word counts more when it is often in this ticket and rare in all others. "Laptop" says a lot, "please" says nothing.
2. **Why logistic regression?** It is fast, small, and I can show which words decided. For short tickets with typical words it is hard to beat by much.
3. **How do you know when the model is unsure?** The highest probability is below 60%, or no word clearly speaks for the team. Without the second rule, "something is wrong since today" went to Hardware with 90%. In the test the model is sure for 81% of the tickets, and 93% of those are right.
4. **How can Java use a scikit-learn model?** The training writes the weights as JSON. Java counts the words, multiplies and calculates the softmax. The tree model is a loop from the root to a leaf. A JUnit test compares examples from Python.
5. **What is gradient boosting?** Many small trees, and each new tree corrects the error of all trees before. The sum goes through the sigmoid function and is a probability.
6. **How did you split the data for the deadline model?** By time. It learned from older incidents and was tested with the newest ones, because in real life it also has to predict the future.
7. **How does outbreak detection work?** The sentence network turns the new ticket into 384 numbers, and it is compared with all open tickets of the last hour. Cosine similarity above 0.55 is the same problem, and three different people make an outbreak. One person with three tickets does not.
8. **What does the transformer do?** It reads the pieces of a text together and gives 384 numbers per piece. I take the mean and make the length 1. Texts with the same meaning point in the same direction, so the cosine is high.
9. **What is WordPiece?** The network knows 30,522 pieces. A known word is one piece, an unknown word is cut into the longest known pieces, like "timecard" into "time" and "##card". I wrote it in about 80 lines of Java and compare it with Python.
10. **How do you calculate with working hours?** Start at the next working moment, use the rest of this day, then go to the next working day until no time is left. Nights, weekends and holidays are skipped. Tests use a holiday on a Friday.
11. **How do live updates work?** The browser opens one request that never ends. After the database commit the server writes the number of the changed incident, and the browser loads it again. Employees get only messages about their own incidents. After a lost connection the browser tries again with longer and longer pauses.
12. **What is optimistic locking?** `@Version` adds a number to each row. If two agents save at the same time, the second one has an old number, gets an error and loads the page again.
13. **What does @Transactional do?** All changes of a method are saved together or not at all. Solving an outbreak with 20 incidents cannot stop in the middle.
14. **What is the N+1 problem?** Loading 20 incidents and then 20 times the reporter. `@EntityGraph` loads both with one query.
15. **Why is open-in-view off?** Otherwise Hibernate keeps the database connection until the answer is written, and hidden queries run while making JSON. I load what I need in the service.
16. **How does Spring Security check a request?** The resource server filter checks the signature and the end of the JWT. `CurrentUser` then reads role and status from the database, so a blocked user is out at once.
17. **Why is CSRF protection off?** The access token is sent in a header, which another website cannot do. The refresh cookie is SameSite=Strict, so it is not sent from other websites.
18. **How does login work?** The server checks the BCrypt hash and returns a short access token (JWT) that stays in memory, plus a refresh token in an HttpOnly cookie. JavaScript cannot read that cookie, so an XSS bug cannot steal it (`SessionService.java`).
19. **What is refresh token rotation?** Every use returns a new refresh token, and the old one ends 30 seconds later. The 30 seconds are needed because a page can be reloaded before the new cookie arrives. Without them, a fast double reload signed the user out, which I found while testing.
20. **How do you stop a user from reading data of others?** Every query filters by owner. A foreign ID gives 404, not 403, so nobody learns that it exists. There are tests for this.

## Questions about devices

- **How does the app work on different devices?** One React app with responsive Tailwind classes. Phones get a bar at the bottom, tablets a menu button, laptops a fixed menu. `frontend/e2e/devices.spec.ts` opens every page in five sizes and fails when something is too wide.
- **What makes it installable?** A manifest with name and icons, and a service worker (`frontend/public/sw.js`) that keeps the files of the app. It never saves answers of the API, because they can hold personal data.
- **Why is there a Caddy container?** Browsers give the camera, the sensors and the service worker only to HTTPS or `localhost`. Caddy makes a certificate for the home network and passes the requests to the app.

## Challenges and solutions

| Challenge | Solution |
| --- | --- |
| Tickets with the same words were in training and test | Equal texts get the same group, a group is only in one part |
| The reporter answered, but the ticket stayed in "waiting" | I compared two Java objects of the same user with `==`. Now their ids are compared, and a test checks it |
| A Python model in a Java application | Export as JSON, own calculation, test with examples of both languages |
| "Something is wrong since today" went to Hardware with 90% | The data was cleaned of small words, so "is" or "today" looked important. Those words are out, and one word must clearly speak for the team |
| The browser class EventSource cannot send a token | I read the stream with fetch, a small function finds the messages |
| A library sent usage data to its producer | I saw it in the log of the container and turned it off with a variable in the Dockerfile |
| First names in the words of the model | Removed with a list of names before training |
| Everybody chooses the highest priority | Two easy questions give the priority |

## Possible improvements

- Learn again every month from tickets that were sent to another team.
- Different working hours for each team.
- Tickets from email.
- Train the sentence network with solved tickets of the own company.
