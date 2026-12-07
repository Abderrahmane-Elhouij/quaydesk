package app.quaydesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.quaydesk.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The settings of the public demo: reset on start, a reset job, and demo sign-ins nobody can break. */
@SpringBootTest(properties = {
        "app.demo.seed=true",
        "app.demo.reset-on-start=true",
        "app.demo.reset-cron=0 0 3 * * *",
        "app.demo.protected-accounts=nadia@quaydesk.test,tomasz@quaydesk.test",
        "app.jobs.scheduling-enabled=false",
        "app.jobs.run-on-startup=false"})
@AutoConfigureMockMvc
@Testcontainers
class PublicDemoIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;

    @Test
    void signInPageCanTellItIsAPublicDemo() throws Exception {
        mvc.perform(get("/api/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicDemo").value(true));
    }

    @Test
    void demoSignInsCannotBeBrokenButOthersCanBeChangedAndAResetUndoesIt() throws Exception {
        String lead = token("nadia@quaydesk.test");
        long tomasz = users.findByEmailIgnoreCase("tomasz@quaydesk.test").orElseThrow().getId();
        long priya = users.findByEmailIgnoreCase("priya@quaydesk.test").orElseThrow().getId();

        mvc.perform(patch("/api/users/" + tomasz).header(HttpHeaders.AUTHORIZATION, "Bearer " + lead)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isConflict());
        mvc.perform(patch("/api/users/" + tomasz).header(HttpHeaders.AUTHORIZATION, "Bearer " + lead)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + lead))
                .andExpect(jsonPath("$[?(@.email=='tomasz@quaydesk.test')].protectedAccount").value(true));

        mvc.perform(patch("/api/users/" + priya).header(HttpHeaders.AUTHORIZATION, "Bearer " + lead)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk());
        assertThat(users.findById(priya).orElseThrow().isActive()).isFalse();

        mvc.perform(post("/api/jobs/demo-reset/run").header(HttpHeaders.AUTHORIZATION, "Bearer " + lead))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));
        assertThat(users.findByEmailIgnoreCase("priya@quaydesk.test").orElseThrow().isActive()).isTrue();

        // the lead's token still works after the reset: the seeded people keep their ids
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + lead))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("nadia@quaydesk.test"));
    }

    private String token(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"demo1234\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }
}
