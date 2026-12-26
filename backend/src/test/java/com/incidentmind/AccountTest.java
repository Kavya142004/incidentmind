package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;

import com.incidentmind.account.User;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class AccountTest extends ApiTest {

    private Map<String, String> form(String email, String password) {
        return Map.of("email", email, "full_name", "Asha Test", "password", password);
    }

    @Test
    void registerAndSignIn() {
        var answer = call(HttpMethod.POST, "/auth/register", form("Asha@Example.com", PASSWORD), null);
        assertThat(answer.status()).isEqualTo(201);
        assertThat(answer.<String>read("$.user.email")).isEqualTo("asha@example.com");
        assertThat(answer.<String>read("$.user.role")).isEqualTo("employee");
        assertThat(answer.body()).doesNotContain("password");
        String cookie = answer.raw().getHeader("Set-Cookie");
        assertThat(cookie).contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth");

        assertThat(call(HttpMethod.POST, "/auth/register", form("asha@example.com", PASSWORD), null).status()).isEqualTo(409);
        assertThat(signIn("asha").get("/me").<String>read("$.full_name")).isEqualTo("Asha Test");
        var wrong = call(HttpMethod.POST, "/auth/login", form("asha@example.com", "wrong-password"), null);
        var unknown = call(HttpMethod.POST, "/auth/login", form("nobody@example.com", "wrong-password"), null);
        assertThat(List.of(wrong.status(), unknown.status())).containsOnly(401);
        assertThat(wrong.body()).isEqualTo(unknown.body());
    }

    @Test
    void checksTheForm() {
        var answer = call(HttpMethod.POST, "/auth/register", Map.of("email", "x", "full_name", "A", "password", "short"), null);
        assertThat(answer.status()).isEqualTo(422);
        assertThat(answer.<Map<String, String>>read("$.error.fields")).containsOnlyKeys("email", "full_name", "password");
        assertThat(call(HttpMethod.POST, "/auth/login", null, null).status()).isEqualTo(422);
        assertThat(call(HttpMethod.GET, "/auth/login", null, null).status()).isEqualTo(405);
    }

    @Test
    void refreshTokenChangesEveryTime() throws Exception {
        employee("asha");
        var login = call(HttpMethod.POST, "/auth/login", form("asha@example.com", PASSWORD), null);
        Cookie first = login.raw().getCookie("refresh_token");
        var second = browser.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").cookie(first)).andReturn().getResponse();
        assertThat(second.getStatus()).isEqualTo(200);
        Cookie next = second.getCookie("refresh_token");
        assertThat(next.getValue()).isNotEqualTo(first.getValue());
        browser.perform(MockMvcRequestBuilders.post("/api/v1/auth/logout").cookie(next)).andReturn();
        var ended = browser.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").cookie(next)).andReturn().getResponse();
        assertThat(ended.getStatus()).isEqualTo(401);
        assertThat(call(HttpMethod.POST, "/auth/refresh", null, null).status()).isEqualTo(401);
    }

    @Test
    void changeProfileAndPassword() {
        var asha = employee("asha");
        assertThat(asha.patch("/me", Map.of("theme", "dark")).<String>read("$.theme")).isEqualTo("dark");
        assertThat(asha.patch("/me", Map.of("theme", "pink")).status()).isEqualTo(422);
        var wrong = Map.of("current_password", "not-this-one", "new_password", "another-password-1");
        assertThat(asha.post("/me/password", wrong).status()).isEqualTo(400);
        var right = Map.of("current_password", PASSWORD, "new_password", "another-password-1");
        assertThat(asha.post("/me/password", right).status()).isEqualTo(200);
    }

    @Test
    void onlyAdministratorsManageUsers() {
        var asha = employee("asha");
        var admin = account("admin", User.Role.admin, null);
        assertThat(asha.get("/admin/users").status()).isEqualTo(403);
        var found = admin.get("/admin/users?q=asha");
        assertThat(found.<Integer>read("$.total")).isEqualTo(1);
        String page = "/admin/users/" + found.<String>read("$.items[0].id");
        var agent = admin.patch(page, Map.of("role", "agent", "team", "STORAGE"));
        assertThat(agent.<String>read("$.team")).isEqualTo("STORAGE");
        assertThat(asha.get("/dashboard").status()).isEqualTo(200); // the new role counts at once
        assertThat(admin.patch(page, Map.of("role", "king")).status()).isEqualTo(422);
        admin.patch(page, Map.of("is_active", false));
        assertThat(asha.get("/me").status()).isEqualTo(401);
        String self = "/admin/users/" + admin.get("/me").<String>read("$.id");
        assertThat(admin.patch(self, Map.of("role", "agent")).status()).isEqualTo(400);
        assertThat(admin.get("/admin/audit?q=user.updated").<Integer>read("$.total")).isEqualTo(2);
    }

    @Test
    void withoutToken() {
        for (String path : List.of("/me", "/incidents", "/dashboard", "/outbreaks", "/admin/users", "/model-card")) {
            assertThat(call(HttpMethod.GET, path, null, null).status()).as(path).isEqualTo(401);
        }
        assertThat(call(HttpMethod.GET, "/me", null, "wrong.token.here").status()).isEqualTo(401);
    }
}
