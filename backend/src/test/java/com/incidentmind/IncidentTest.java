package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;

import com.incidentmind.account.User;
import com.incidentmind.incident.Team;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IncidentTest extends ApiTest {

    private static final Map<String, String> LAPTOP = report("Laptop battery is broken", "The laptop battery is empty after ten minutes.");

    private static Map<String, String> report(String title, String description) {
        return Map.of("title", title, "description", description, "who", "ME", "work", "STOPPED");
    }

    private Account agent() {
        return account("agent", User.Role.agent, Team.HARDWARE);
    }

    private String create(Account by, Map<String, String> form) {
        var answer = by.post("/incidents", form);
        assertThat(answer.status()).isEqualTo(201);
        return "/incidents/" + answer.<Integer>read("$.id");
    }

    @Test
    void theModelChoosesTheTeam() {
        var agent = agent();
        var asha = employee("asha");
        var created = asha.post("/incidents", LAPTOP);
        assertThat(created.<String>read("$.team")).isEqualTo("HARDWARE");
        assertThat(created.<Integer>read("$.priority")).isEqualTo(3); // one person, but work stopped
        assertThat(agent.get("/notifications").<String>read("$.items[0].title")).isEqualTo("New for Hardware");

        var unclear = asha.post("/incidents", report("Question", "I do not know who can help me with this."));
        assertThat(unclear.<String>read("$.team")).isNull();
        assertThat(agent.get("/incidents?unclear=true").<Integer>read("$.total")).isEqualTo(1);
        assertThat(agent.get("/incidents?team=HARDWARE&q=battery").<Integer>read("$.total")).isEqualTo(1);
    }

    @Test
    void fromReportToClosed() {
        var agent = agent();
        var asha = employee("asha");
        String page = create(asha, LAPTOP);
        assertThat(asha.post(page + "/take", null).status()).isEqualTo(403);
        assertThat(agent.post(page + "/take", null).<String>read("$.incident.status")).isEqualTo("ACTIVE");
        agent.post(page + "/wait", Map.of("text", "How old is it?"));
        assertThat(asha.get(page).<String>read("$.incident.status")).isEqualTo("WAITING");
        assertThat(asha.post(page + "/comments", Map.of("text", "Two years")).<String>read("$.incident.status")).isEqualTo("ACTIVE");
        assertThat(asha.post(page + "/confirm", Map.of("works", true)).status()).isEqualTo(409);
        agent.post(page + "/resolve", Map.of("text", "New battery"));
        assertThat(agent.post(page + "/confirm", Map.of("works", true)).status()).isEqualTo(403);
        var again = asha.post(page + "/confirm", Map.of("works", false, "text", "Still empty"));
        assertThat(again.<String>read("$.incident.status")).isEqualTo("ACTIVE");
        agent.post(page + "/resolve", Map.of("text", "New laptop"));
        var closed = asha.post(page + "/confirm", Map.of("works", true));
        assertThat(closed.<String>read("$.incident.status")).isEqualTo("CLOSED");
        assertThat(closed.<String>read("$.solution")).isEqualTo("New laptop");
        assertThat(asha.post(page + "/comments", Map.of("text", "Thanks")).status()).isEqualTo(409);
        assertThat(closed.<List<Object>>read("$.events")).hasSize(8);
    }

    @Test
    void anotherTeam() {
        var agent = agent();
        String page = create(employee("asha"), LAPTOP);
        assertThat(agent.post(page + "/team", Map.of("team", "HARDWARE")).status()).isEqualTo(400);
        var moved = agent.post(page + "/team", Map.of("team", "PURCHASE"));
        assertThat(moved.<String>read("$.incident.team")).isEqualTo("PURCHASE");
        assertThat(moved.<String>read("$.incident.status")).isEqualTo("NEW");
        assertThat(agent.post(page + "/team", Map.of("team", "KITCHEN")).status()).isEqualTo(422);
    }

    @Test
    void employeesSeeOnlyTheirOwn() {
        String page = create(employee("asha"), LAPTOP);
        var kabir = employee("kabir");
        assertThat(kabir.get(page).status()).isEqualTo(404);
        assertThat(kabir.post(page + "/comments", Map.of("text", "Hello")).status()).isEqualTo(404);
        assertThat(kabir.get("/incidents").<Integer>read("$.total")).isZero();
        assertThat(kabir.get("/dashboard").status()).isEqualTo(403);
        assertThat(kabir.get("/outbreaks").status()).isEqualTo(403);
        assertThat(kabir.get("/incidents/999999").status()).isEqualTo(404);
    }

    @Test
    void solvedIncidentsHelpTheNextPerson() {
        var agent = agent();
        var asha = employee("asha");
        agent.post(create(asha, LAPTOP) + "/resolve", Map.of("text", "Ordered a new battery"));
        var answer = asha.post("/incidents/suggest", Map.of("text", "my laptop battery is empty"));
        assertThat(answer.<String>read("$.similar[0].solution")).isEqualTo("Ordered a new battery");
        assertThat(answer.<String>read("$.answer.team")).isEqualTo("HARDWARE");
        var other = asha.post("/incidents/suggest", Map.of("text", "annual leave"));
        assertThat(other.<List<Object>>read("$.similar")).isEmpty();
    }

    @Test
    void manyReportsAreAnOutbreak() {
        var agent = agent();
        var form = report("Printer does not print", "The printer on our floor does not print any pages.");
        var asha = employee("asha");
        create(asha, form);
        create(asha, form); // the same person again is not an outbreak
        create(employee("kabir"), report("Printing does not work", "I sent a document, but no paper comes out of the printer."));
        create(employee("neha"), report("Annual leave", "My annual leave is not in the timecard."));
        assertThat(agent.get("/outbreaks").<List<Object>>read("$")).isEmpty();
        String last = create(employee("rohan"), report("Printer broken", "The printer does not print pages today."));

        var outbreak = agent.get("/outbreaks");
        assertThat(outbreak.<List<Object>>read("$[0].incidents")).hasSize(4);
        String page = "/outbreaks/" + outbreak.<Integer>read("$[0].id") + "/resolve";
        assertThat(asha.post(page, Map.of("text", "I fixed it")).status()).isEqualTo(403);
        assertThat(agent.post(page, Map.of("text", "Restarted the print server")).<Integer>read("$.solved")).isEqualTo(4);
        assertThat(agent.post(page, Map.of("text", "Again")).status()).isEqualTo(409);
        assertThat(agent.get(last).<String>read("$.solution")).isEqualTo("Restarted the print server");
        assertThat(agent.get("/incidents").<Integer>read("$.total")).isEqualTo(1);
    }

    @Test
    void dashboardShowsLateIncidentsFirst() {
        var agent = agent();
        var asha = employee("asha");
        String late = create(asha, LAPTOP);
        create(asha, report("Laptop does not start", "The screen of my laptop stays black."));
        database.sql("UPDATE incidents SET created_at = created_at - INTERVAL 9 DAY, due_at = due_at - INTERVAL 9 DAY WHERE id = ?")
                .param(late.replace("/incidents/", "")).update();
        var dashboard = agent.get("/dashboard");
        assertThat(dashboard.<Integer>read("$.open")).isEqualTo(2);
        assertThat(dashboard.<Integer>read("$.late")).isEqualTo(1);
        assertThat(dashboard.<Integer>read("$.teams.HARDWARE")).isEqualTo(2);
        assertThat(dashboard.<Boolean>read("$.urgent[0].late")).isTrue();
        assertThat(dashboard.<String>read("$.urgent[0].risk")).isNull();
        assertThat(dashboard.<String>read("$.urgent[1].risk")).isIn("LOW", "MEDIUM", "HIGH");
        assertThat(dashboard.<Double>read("$.average_hours")).isNull();
        agent.post(late + "/resolve", Map.of("text", "New battery"));
        assertThat(agent.get("/dashboard").<Double>read("$.in_time")).isZero();
        assertThat(agent.get("/model-card").<Integer>read("$.router.test.tickets")).isGreaterThan(1000);
    }

    @Test
    void theClockStandsStillWhileThePersonHasToAnswer() {
        var agent = agent();
        var asha = employee("asha");
        String page = create(asha, Map.of("title", "Mail server is down", "description", "Nobody gets any emails.",
                "who", "COMPANY", "work", "STOPPED")); // priority 1: four hours, also at night
        agent.post(page + "/wait", Map.of("text", "Since when?"));
        String id = page.replace("/incidents/", "");
        database.sql("UPDATE incidents SET created_at = created_at - INTERVAL 10 HOUR, due_at = due_at - INTERVAL 10 HOUR, "
                + "waiting_since = waiting_since - INTERVAL 9 HOUR WHERE id = ?").param(id).update();
        assertThat(asha.get(page).<Boolean>read("$.incident.late")).isFalse();
        var answered = asha.post(page + "/comments", Map.of("text", "Since this morning"));
        assertThat(answered.<Boolean>read("$.incident.late")).isFalse(); // one hour is used, three are left
        long left = database.sql("SELECT TIMESTAMPDIFF(MINUTE, UTC_TIMESTAMP(), due_at) FROM incidents WHERE id = ?")
                .param(id).query(Long.class).single();
        assertThat(left).isBetween(175L, 180L);
    }
}
