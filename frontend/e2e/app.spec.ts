import { expect, test, type Browser } from "@playwright/test";

const password = "correct-horse-battery";
const demoPassword = process.env.DEMO_PASSWORD ?? "demo-pass-12345";

async function newEmployee(browser: Browser, name: string) {
  const page = await (await browser.newContext()).newPage();
  await page.goto("/register");
  await page.getByLabel("Full name").fill(`${name} Test`);
  await page.getByLabel("Email").fill(`${name}-${Date.now()}@example.com`);
  await page.getByLabel("Password").fill(password);
  await page.getByRole("button", { name: "Create account" }).click();
  await expect(page.getByRole("heading", { name: `Hello ${name}` })).toBeVisible();
  return page;
}

async function agent(browser: Browser) {
  const page = await (await browser.newContext()).newPage();
  await page.goto("/login");
  await page.getByLabel("Email").fill("agent2@example.com");
  await page.getByLabel("Password").fill(demoPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible();
  return page;
}

test("a visitor tries the model on the start page", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByText("Goes to Hardware")).toBeVisible();
  await page.getByLabel("What is wrong?").fill("My annual leave is wrong");
  await expect(page.getByText("Goes to HR Support")).toBeVisible();
  await page.getByRole("button", { name: "Same problem as yesterday" }).click();
  await expect(page.getByText("Not clear enough.")).toBeVisible();
});

test("from a report to a closed incident", async ({ browser }) => {
  const employee = await newEmployee(browser, "Asha");
  await employee.getByRole("link", { name: "Report a problem" }).first().click();
  await employee.getByLabel("What is wrong?").fill("Laptop battery is empty after minutes");
  await employee
    .getByLabel("Describe it")
    .fill("The battery of my laptop is empty after 20 minutes.");
  await expect(employee.getByText("Battery was broken.")).toBeVisible();
  await expect(employee.getByText(/Goes to Hardware/)).toBeVisible();
  await employee.getByLabel("Can you still work?").selectOption("STOPPED");
  await employee.getByRole("button", { name: "Send" }).click();
  await expect(employee.getByText("Nobody works on it yet.")).toBeVisible();
  const path = new URL(employee.url()).pathname;

  const desk = await agent(browser);
  await desk.goto(path);
  await desk.getByRole("button", { name: "I take it" }).click();
  await expect(desk.getByText("Arjun Nair works on it.")).toBeVisible();
  await desk.getByLabel("Message").fill("How old is the laptop?");
  await desk.getByRole("button", { name: "Ask and wait" }).click();
  await expect(desk.getByText("Waits for an answer")).toBeVisible();

  // The page of the employee changes without a reload
  await employee.getByLabel("Your answer").fill("Three years");
  await employee.getByRole("button", { name: "Comment" }).click();
  await expect(employee.getByText("In work")).toBeVisible();

  await expect(desk.getByText("Three years")).toBeVisible();
  await desk.getByRole("button", { name: "Use this text" }).first().click();
  await desk.getByRole("button", { name: "Solve with this text" }).click();
  await expect(desk.getByText("Solved in time")).toBeVisible();

  await expect(employee.getByRole("heading", { name: "Does it work again?" })).toBeVisible();
  await employee.getByRole("button", { name: "Yes, close it" }).click();
  await expect(employee.getByText("Closed, the solution works")).toBeVisible();
});

test("three people with the same problem get one solution", async ({ browser }) => {
  // The same problem, but everybody uses other words
  const now = Date.now();
  const title = `Printer does not print ${now}`;
  const reports = [
    ["Kabir", title, "The printer on our floor does not print any pages."],
    ["Neha", `Printing does not work ${now}`, "I sent a document, but no paper comes out."],
    ["Rohan", `Printer problem ${now}`, "Only empty paper comes out when I print."],
  ];
  const people = [];
  for (const [name, title, text] of reports) {
    const page = await newEmployee(browser, name);
    await page.goto("/app/new");
    await page.getByLabel("What is wrong?").fill(title);
    await page.getByLabel("Describe it").fill(text);
    await page.getByRole("button", { name: "Send" }).click();
    await expect(page.getByRole("heading", { name: title })).toBeVisible();
    people.push(page);
  }
  const desk = await agent(browser);
  await desk.goto("/app/outbreaks");
  await expect(desk.getByRole("heading", { name: title })).toBeVisible();
  await desk.getByLabel("Solution for everybody").first().fill("Restarted the print server");
  await desk.getByRole("button", { name: "Solve all 3" }).click();
  await expect(desk.getByText("3 incidents solved")).toBeVisible();
  await expect(people[0].getByText("Restarted the print server")).toBeVisible();
});

test("an administrator changes the holidays", async ({ page }) => {
  await page.goto("/login");
  await page.getByLabel("Email").fill("admin@example.com");
  await page.getByLabel("Password").fill(demoPassword);
  await page.getByRole("button", { name: "Sign in" }).click();
  await expect(page.getByRole("heading", { name: "Overview" })).toBeVisible();
  await page.goto("/app/calendar");
  await page.getByLabel("Day", { exact: true }).fill("2031-08-15");
  await page.getByLabel("Name", { exact: true }).fill("Independence Day");
  await page.getByRole("button", { name: "Add holiday" }).click();
  await expect(page.getByText("Fri, 15 August 2031")).toBeVisible();
  await page.getByRole("button", { name: "Delete Independence Day" }).last().click();
  await expect(page.getByText("Fri, 15 August 2031")).toBeHidden();
});

test("employees cannot open the pages of the service desk", async ({ browser }) => {
  const page = await newEmployee(browser, "Sara");
  await page.goto("/app/outbreaks");
  await expect(page.getByRole("heading", { name: "Hello Sara" })).toBeVisible();
  await page.goto("/app/incidents/1");
  await expect(page.getByText("Incident not found.")).toBeVisible();
});
