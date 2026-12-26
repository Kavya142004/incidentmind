package com.incidentmind;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The application also sends the built React files. */
class FrontendTest extends ApiTest {

    @DynamicPropertySource
    static void folder(DynamicPropertyRegistry settings) throws IOException {
        Path folder = Files.createTempDirectory("frontend");
        Files.createDirectory(folder.resolve("assets"));
        Files.writeString(folder.resolve("index.html"), "<h1>React</h1>");
        Files.writeString(folder.resolve("assets/app.js"), "run()");
        settings.add("app.static-dir", folder::toString);
    }

    @Test
    void sendsThePages() throws Exception {
        assertThat(browser.perform(get("/")).andReturn().getResponse().getForwardedUrl()).isEqualTo("/index.html");
        var page = browser.perform(get("/app/incidents/5")).andReturn().getResponse();
        assertThat(page.getContentAsString()).isEqualTo("<h1>React</h1>");
        assertThat(page.getHeader("Content-Security-Policy")).contains("default-src 'self'");
        var script = browser.perform(get("/assets/app.js")).andReturn().getResponse();
        assertThat(script.getHeader("Cache-Control")).contains("immutable");
        assertThat(browser.perform(get("/assets/no.js")).andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(browser.perform(get("/../application.yml")).andReturn().getResponse().getContentAsString())
                .doesNotContain("datasource");
        assertThat(browser.perform(get("/api/nope")).andReturn().getResponse().getStatus()).isEqualTo(401);
    }
}
