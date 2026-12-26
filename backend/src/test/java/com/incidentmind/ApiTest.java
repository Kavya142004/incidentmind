package com.incidentmind;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import com.incidentmind.account.User;
import com.incidentmind.account.UserRepository;
import com.incidentmind.incident.Team;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/** Starts the whole application with a real MySQL and cleans the tables before every test. */
@SpringBootTest
@ActiveProfiles("test")
abstract class ApiTest {

    static final String PASSWORD = "correct-horse-battery";

    @Autowired WebApplicationContext context;
    @Autowired JdbcClient database;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired ObjectMapper json;
    MockMvc browser;

    @BeforeEach
    void clean() {
        browser = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        for (String table : new String[] {"incident_events", "incidents", "outbreaks", "audit_logs", "users", "holidays"}) {
            database.sql("DELETE FROM " + table).update();
        }
    }

    /** One answer of the API. read("$.a.b") finds a value in the JSON. */
    record Answer(int status, String body, MockHttpServletResponse raw) {
        <T> T read(String path) {
            return JsonPath.read(body, path);
        }
    }

    /** A signed-in person. */
    class Account {
        final String token;

        Account(String token) {
            this.token = token;
        }

        Answer get(String path) {
            return call(HttpMethod.GET, path, null, token);
        }

        Answer post(String path, Object body) {
            return call(HttpMethod.POST, path, body, token);
        }

        Answer delete(String path) {
            return call(HttpMethod.DELETE, path, null, token);
        }

        Answer patch(String path, Object body) {
            return call(HttpMethod.PATCH, path, body, token);
        }
    }

    Answer call(HttpMethod method, String path, Object body, String token) {
        try {
            var request = MockMvcRequestBuilders.request(method, "/api/v1" + path).contentType(MediaType.APPLICATION_JSON);
            if (body != null) {
                request.content(json.writeValueAsString(body));
            }
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            var response = browser.perform(request).andReturn().getResponse();
            response.setCharacterEncoding("UTF-8");
            return new Answer(response.getStatus(), response.getContentAsString(), response);
        } catch (Exception error) {
            throw new AssertionError(error);
        }
    }

    Account account(String name, User.Role role, Team team) {
        var user = new User(name + "@example.com", name + " Test", passwords.encode(PASSWORD));
        user.setRole(role);
        user.setTeam(team);
        users.save(user);
        return signIn(name);
    }

    Account employee(String name) {
        return account(name, User.Role.employee, null);
    }

    Account signIn(String name) {
        var form = java.util.Map.of("email", name + "@example.com", "password", PASSWORD);
        return new Account(call(HttpMethod.POST, "/auth/login", form, null).read("$.access_token"));
    }
}
