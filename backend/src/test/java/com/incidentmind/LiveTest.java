package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;

import com.incidentmind.account.User;
import com.incidentmind.incident.Team;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Live messages and the API page, over a real connection. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LiveTest extends ApiTest {

    @LocalServerPort int port;
    private final HttpClient client = HttpClient.newHttpClient();

    /** Reads the data lines of the stream in the background. */
    private BlockingQueue<String> listen(Account account) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/live"))
                .header("Authorization", "Bearer " + account.token).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        var messages = new LinkedBlockingQueue<String>();
        Thread.ofVirtual().start(() -> {
            try (var lines = new BufferedReader(new InputStreamReader(response.body()))) {
                lines.lines().filter(line -> line.startsWith("data:")).forEach(messages::add);
            } catch (Exception closed) {
                messages.add("closed");
            }
        });
        return messages;
    }

    @Test
    void browsersGetChangesAtOnce() throws Exception {
        var agent = listen(account("agent", User.Role.agent, Team.HARDWARE));
        var asha = employee("asha");
        var own = listen(asha);
        var other = listen(employee("kabir"));
        int id = asha.post("/incidents", Map.of("title", "Laptop is broken", "description", "The screen stays black.",
                "who", "ME", "work", "STOPPED")).read("$.id");
        String expected = "data: {\"id\":" + id + "}";
        assertThat(agent.poll(5, TimeUnit.SECONDS)).isEqualTo(expected);
        assertThat(own.poll(5, TimeUnit.SECONDS)).isEqualTo(expected);
        assertThat(other.poll(500, TimeUnit.MILLISECONDS)).isNull(); // not the incident of this person
    }

    @Test
    void liveNeedsASignIn() throws Exception {
        assertThat(get("/api/v1/live").statusCode()).isEqualTo(401);
    }

    @Test
    void theApiDescribesItself() throws Exception {
        var description = get("/v3/api-docs");
        assertThat(description.statusCode()).isEqualTo(200);
        assertThat(description.body()).contains("/api/v1/incidents/{id}/resolve", "/api/v1/calendar");
        assertThat(get("/swagger-ui/index.html").body()).contains("Swagger UI");
    }

    private HttpResponse<String> get(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
