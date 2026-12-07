package app.quaydesk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import app.quaydesk.jobs.SlaMonitorJob;
import app.quaydesk.user.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs against a real PostgreSQL with the demo data loaded; jobs are triggered by hand. */
@SpringBootTest(properties = {
        "app.demo.seed=true",
        "app.jobs.scheduling-enabled=false",
        "app.jobs.run-on-startup=false"})
@AutoConfigureMockMvc
@Testcontainers
class ApiIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final String LEAD = "nadia@quaydesk.test";
    private static final String TOMASZ = "tomasz@quaydesk.test";
    private static final String PRIYA = "priya@quaydesk.test";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired SlaMonitorJob slaMonitor;

    @Test
    void requestsWithoutTokenAreRejected() throws Exception {
        mvc.perform(get("/api/tickets")).andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + LEAD + "\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect"));
    }

    @Test
    void browserPostsWithAnOriginHeaderAreAccepted() throws Exception {
        // Browsers send Origin on every POST; behind a proxy that must not be mistaken for a CORS request.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.ORIGIN, "http://localhost:8080")
                        .content("{\"email\":\"" + LEAD + "\",\"password\":\"demo1234\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void deactivatedPeopleCannotSignIn() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"grace@quaydesk.test\",\"password\":\"demo1234\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void agentsCannotUseLeadOnlyEndpoints() throws Exception {
        String agent = token(TOMASZ);
        mvc.perform(as(agent, get("/api/users"))).andExpect(status().isForbidden());
        mvc.perform(as(agent, get("/api/jobs"))).andExpect(status().isForbidden());
        mvc.perform(as(agent, multipart("/api/imports/tickets/check").file(csv("subject\nx\n"))))
                .andExpect(status().isForbidden());
        mvc.perform(as(agent, get("/api/users/directory"))).andExpect(status().isOk());
    }

    @Test
    void listFiltersPagesAndSortsOnTheServer() throws Exception {
        JsonNode page = read(mvc.perform(as(token(LEAD),
                get("/api/tickets?status=CLOSED&category=BUG&size=10&sort=dueAt,asc"))));

        assertThat(page.get("totalItems").asLong()).isGreaterThan(10);
        assertThat(page.get("items")).hasSize(10);
        Instant previous = Instant.MIN;
        for (JsonNode item : page.get("items")) {
            assertThat(item.get("status").asText()).isEqualTo("CLOSED");
            assertThat(item.get("category").asText()).isEqualTo("BUG");
            Instant due = Instant.parse(item.get("dueAt").asText());
            assertThat(due).isAfterOrEqualTo(previous);
            previous = due;
        }
    }

    @Test
    void searchMatchesTheTicketReference() throws Exception {
        JsonNode page = read(mvc.perform(as(token(LEAD), get("/api/tickets?q=QD-1005"))));
        assertThat(page.get("items").get(0).get("reference").asText()).isEqualTo("QD-1005");
    }

    @Test
    void unknownSortFieldIsABadRequest() throws Exception {
        mvc.perform(as(token(LEAD), get("/api/tickets?sort=password"))).andExpect(status().isBadRequest());
    }

    @Test
    void agentsWorkTheirOwnTicketsOnly() throws Exception {
        String tomasz = token(TOMASZ);
        String priya = token(PRIYA);
        long tomaszId = users.findByEmailIgnoreCase(TOMASZ).orElseThrow().getId();
        long priyaId = users.findByEmailIgnoreCase(PRIYA).orElseThrow().getId();

        // a fresh unassigned ticket logged by the lead
        long id = read(mvc.perform(as(token(LEAD), post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("subject", "Rota prints on two pages", "customerId", 1,
                        "priority", "HIGH", "category", "BUG")))))).get("id").asLong();

        // Tomasz picks it up: assignment moves it from New to Open
        mvc.perform(as(tomasz, put("/api/tickets/" + id + "/assignee").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":" + tomaszId + "}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignee.id").value(tomaszId))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.permissions.canEdit").value(true));

        // Priya can neither take it over nor change it
        mvc.perform(as(priya, put("/api/tickets/" + id + "/assignee").contentType(MediaType.APPLICATION_JSON)
                .content("{\"userId\":" + priyaId + "}"))).andExpect(status().isForbidden());
        mvc.perform(as(priya, patch("/api/tickets/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"RESOLVED\"}"))).andExpect(status().isForbidden());
        // ...but she can still leave a note
        mvc.perform(as(priya, post("/api/tickets/" + id + "/comments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Seen this before, check the print scale.\"}"))).andExpect(status().isCreated());

        // Tomasz resolves it inside the target
        mvc.perform(as(tomasz, patch("/api/tickets/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slaState").value("MET"))
                .andExpect(jsonPath("$.nextStatuses[0]").value("OPEN"));

        // resolved tickets can only be reopened or closed
        mvc.perform(as(tomasz, patch("/api/tickets/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PENDING\"}"))).andExpect(status().isConflict());
    }

    @Test
    void csvCheckReportsEachProblemAndImportSkipsBadRows() throws Exception {
        String lead = token(LEAD);
        String file = """
                subject,customer,priority,category,channel,created_at,assignee_email,description
                Holiday export is empty,Fennick Studio,medium,bug,email,2026-11-30,,Started this week
                Can't add a second site,Nobody Ltd,low,question,,,,
                Rota colours reset,Fennick Studio,critical,bug,,,,
                Holiday export is empty,Fennick Studio,medium,bug,,,,
                Need SSO for contractors,Kestrel Dental Group,high,access,portal,,tomasz@quaydesk.test,
                """;

        mvc.perform(as(lead, multipart("/api/imports/tickets/check").file(csv(file))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(5))
                .andExpect(jsonPath("$.validRows").value(2))
                .andExpect(jsonPath("$.invalidRows").value(3))
                .andExpect(jsonPath("$.errors[0].row").value(3))
                .andExpect(jsonPath("$.errors[0].column").value("customer"))
                .andExpect(jsonPath("$.errors[1].column").value("priority"))
                .andExpect(jsonPath("$.errors[2].message").value("Same subject and customer as row 2"))
                .andExpect(jsonPath("$.imported").doesNotExist());

        mvc.perform(as(lead, multipart("/api/imports/tickets").file(csv(file))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(2));

        JsonNode found = read(mvc.perform(as(lead, get("/api/tickets").param("q", "Need SSO for contractors"))));
        assertThat(found.get("items").get(0).get("assignee").get("name").asText()).isEqualTo("Tomasz Wiley");
    }

    @Test
    void csvWithoutRequiredColumnsIsRejectedUpFront() throws Exception {
        mvc.perform(as(token(LEAD), multipart("/api/imports/tickets/check").file(csv("subject,customer\nA,B\n"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Missing required columns")));
    }

    @Test
    void slaMonitorFlagsOverdueTicketsOnce() throws Exception {
        String lead = token(LEAD);
        long id = read(mvc.perform(as(lead, post("/api/tickets").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("subject", "Shift swap request stuck", "customerId", 2,
                        "priority", "URGENT", "category", "BUG")))))).get("id").asLong();
        jdbc.update("update ticket set created_at = now() - interval '6 hours', due_at = now() - interval '2 hours' where id = ?", id);

        assertThat(slaMonitor.execute().processed()).isGreaterThanOrEqualTo(1);
        assertThat(slaMonitor.execute().processed()).isZero();

        JsonNode detail = read(mvc.perform(as(lead, get("/api/tickets/" + id))));
        assertThat(detail.get("slaState").asText()).isEqualTo("BREACHED");
        List<String> types = detail.get("activity").findValuesAsText("type");
        assertThat(types).contains("SLA");
    }

    @Test
    void dashboardHasAThirtyDayTrend() throws Exception {
        mvc.perform(as(token(TOMASZ), get("/api/dashboard")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trend.length()").value(30))
                .andExpect(jsonPath("$.kpis.openTickets").isNumber())
                .andExpect(jsonPath("$.workload").isArray());
    }

    @Test
    void dashboardCountsMatchTheListTheyLinkTo() throws Exception {
        String lead = token(LEAD);
        JsonNode kpis = read(mvc.perform(as(lead, get("/api/dashboard")))).get("kpis");
        long atRisk = read(mvc.perform(as(lead, get("/api/tickets?due=AT_RISK")))).get("totalItems").asLong();
        long overdue = read(mvc.perform(as(lead, get("/api/tickets?due=OVERDUE")))).get("totalItems").asLong();
        long unassigned = read(mvc.perform(as(lead, get("/api/tickets?status=NEW,OPEN,PENDING&unassigned=true"))))
                .get("totalItems").asLong();

        assertThat(atRisk).isEqualTo(kpis.get("atRisk").asLong());
        assertThat(overdue).isEqualTo(kpis.get("breachedOpen").asLong());
        assertThat(unassigned).isEqualTo(kpis.get("unassigned").asLong());
    }

    // ------------------------------------------------------------------ helpers

    private String token(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"demo1234\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private JsonNode read(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        String body = result.andExpect(status().is2xxSuccessful()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return json.readTree(body);
    }

    private static MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "tickets.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
