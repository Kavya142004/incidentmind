package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;

import com.incidentmind.demo.Commands;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;

class DemoTest extends ApiTest {

    @Autowired Commands commands;

    @Test
    void visitorsCanTryTheModel() {
        var answer = call(HttpMethod.POST, "/try", Map.of("text", "My laptop does not start"), null);
        assertThat(answer.status()).isEqualTo(200);
        assertThat(answer.<String>read("$.answer.team")).isEqualTo("HARDWARE");
        Map<String, Number> chances = answer.read("$.chances");
        assertThat(chances).hasSize(8);
        assertThat(chances.values().stream().mapToDouble(Number::doubleValue).sum()).isBetween(0.999, 1.001);
        assertThat(call(HttpMethod.POST, "/try", Map.of("text", " "), null).status()).isEqualTo(422);
    }

    @Test
    void demoData() throws Exception {
        assertThat(commands.seed()).contains("demo-pass-12345");
        var form = Map.of("email", "agent@example.com", "password", "demo-pass-12345");
        var agent = new Account(call(HttpMethod.POST, "/auth/login", form, null).read("$.access_token"));
        assertThat(agent.get("/incidents?status=solved").<Integer>read("$.total")).isEqualTo(16);
        assertThat(agent.get("/incidents").<Integer>read("$.total")).isEqualTo(10);
        assertThat(agent.get("/outbreaks").<List<Object>>read("$[0].incidents")).hasSize(4);
    }

    @Test
    void administratorFromTheCommandLine() {
        commands.createAdmin("Boss@example.com", "short");
        assertThat(users.count()).isZero();
        commands.createAdmin("Boss@example.com", "long-enough-password");
        assertThat(users.findByEmail("boss@example.com").orElseThrow().getRole().name()).isEqualTo("admin");
    }
}
