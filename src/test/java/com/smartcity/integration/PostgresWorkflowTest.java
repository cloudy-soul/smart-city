package com.smartcity.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartcity.service.PasswordResetDelivery;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.smartcity.config.LegacyWorkflowTestConfig;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(LegacyWorkflowTestConfig.class)
@EnabledIfEnvironmentVariable(named = "SMARTCITY_TEST_DATABASE_URL", matches = "jdbc:postgresql:.+")
class PostgresWorkflowTest {

    private static final String SCHEMA = "test_" + UUID.randomUUID().toString().replace("-", "");
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry properties) {
        String url = System.getenv("SMARTCITY_TEST_DATABASE_URL");
        properties.add("spring.datasource.url", () -> url);
        properties.add("spring.datasource.username", () -> System.getenv().getOrDefault("SMARTCITY_TEST_DB_USER", "app"));
        properties.add("spring.datasource.password", () -> System.getenv().getOrDefault("SMARTCITY_TEST_DB_PASSWORD", ""));
        properties.add("spring.datasource.hikari.connection-init-sql", () -> "SET search_path TO " + SCHEMA);
        properties.add("spring.flyway.locations", () -> "classpath:db/migration,classpath:db/fixtures");
        properties.add("spring.flyway.enabled", () -> true);
        properties.add("spring.flyway.schemas", () -> SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.flyway.placeholders.demo-enabled", () -> true);
        properties.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
        properties.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        properties.add("app.demo.enabled", () -> true);
        properties.add("app.cv.directory", () -> uploads.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Autowired WebApplicationContext web;
    @Autowired ResetInbox resetInbox;

    @TestConfiguration
    static class ResetTestConfiguration {
        @Bean ResetInbox passwordResetDelivery() {
            return new ResetInbox();
        }
    }

    static class ResetInbox implements PasswordResetDelivery {
        private final Map<String, String> messages = new ConcurrentHashMap<>();

        @Override
        public void deliver(String email, String token) {
            messages.put(email, token);
        }

        String take(String email) {
            return messages.remove(email);
        }
    }

    @Test
    void migrationsStartAndSeedIsRepeatable() throws Exception {
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("15");
        flyway.migrate();
        assertThat(jdbc.queryForObject("select count(*) from " + SCHEMA + ".userses where user_code = ?",
                Long.class, "casablanca-demo-resident")).isEqualTo(1);
        for (String endpoint : List.of("tourism_places", "educational_institutions", "sport_events", "jobs", "companies")) {
            mvc.perform(get("/api/" + endpoint)).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").isNumber());
        }
    }

    @Test
    void tourismCrudPersistsAndDeletesTheJoinedRow() throws Exception {
        long city = idOf(mvc.perform(get("/api/cities")).andReturn(), true);
        String body = """
                {"name":"Integration walk","description":"Test listing","latitude":33.58,"longitude":-7.64,
                 "address":"Maarif","cityId":%d,"category":"Culture","openingHours":"Daily","rating":4}
                """.formatted(city);
        String api = "/api/tourism_places";
        long id = idOf(mvc.perform(post(api).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn(), false);
        String path = api + "/" + id;
        var original = get("/api/search").param("q", "integration walk").param("category", "Culture");
        mvc.perform(original).andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(body.replace("Integration walk", "Edited walk")))
                .andExpect(status().isOk());
        mvc.perform(get(path)).andExpect(jsonPath("$.name").value("Edited walk"));
        mvc.perform(original).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/search").param("q", "edited walk").param("category", "Culture"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mvc.perform(get("/api/search").param("q", "edited walk").param("category", "Outdoors"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        assertThat(jdbc.queryForObject("select p.name from " + SCHEMA + ".places p join " + SCHEMA
                + ".tourism_places t using (id) where t.id = ?", String.class, id)).isEqualTo("Edited walk");
        mvc.perform(delete(path)).andExpect(status().isNoContent());
        mvc.perform(get(path)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from " + SCHEMA + ".places where id = ?", Long.class, id)).isZero();
    }

    @Test
    void venueSlotsRejectOverlapAndAllowAdjacentTimes() throws Exception {
        long venue = idOf(mvc.perform(get("/api/venues")).andReturn(), true);
        String url = "/api/venue_slots";
        String first = """
                {"venueId":%d,"startsAt":"2099-01-01T10:00:00","endsAt":"2099-01-01T11:00:00"}
                """.formatted(venue);
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(first))
                .andExpect(status().isCreated());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(first.replace("10:00:00", "10:30:00")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The venue already has a slot during that time."));
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(first.replace("10:00:00", "11:00:00")))
                .andExpect(status().isBadRequest());
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(first.replace("11:00:00", "12:00:00").replace("10:00:00", "11:00:00")))
                .andExpect(status().isCreated());
    }

    @Test
    void studentProfileEditPreservesBothCvAssociations() throws Exception {
        long cv = jdbc.queryForObject("""
                insert into cvs(title, description, last_update, file_type, storage_server, storage_path, file_name, file_extension)
                values ('Profile CV', '', now(), 'application/pdf', 'local', 'profile.pdf', 'profile.pdf', 'pdf')
                returning id
                """, Long.class);
        long institution = idOf(mvc.perform(get("/api/educational_institutions")).andReturn(), true);
        String url = "/api/studentses";
        long student = idOf(mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentID":920001,"CVId":%d,"cvsIds":[%d]}
                                """.formatted(cv, cv)))
                .andExpect(status().isCreated()).andReturn(), false);
        mvc.perform(put(url + "/" + student).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentID":920002,"educationalInstitutionId":%d}
                                """.formatted(institution)))
                .andExpect(status().isOk());
        mvc.perform(get(url + "/" + student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.studentID").value(920002))
                .andExpect(jsonPath("$.educationalInstitutionId").value(institution))
                .andExpect(jsonPath("$.CVId").value(cv))
                .andExpect(jsonPath("$.cvsIds[0]").value(cv));
    }

    @Test
    void rejectedApplicationIsTerminalAndMalformedStatusIsBadRequest() throws Exception {
        var superAdmin = registerAccount();
        provisionRole(superAdmin, 5);
        long application = idOf(mvc.perform(post("/api/job_applications").session(superAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationDate\":\"2026-01-01T00:00:00Z\"}"))
                .andExpect(status().isCreated()).andReturn(), false);
        String url = "/api/job_applications/" + application + "/status";
        for (String payload : List.of("{}", "{\"status\":1}", "{\"status\":\"REVIEWED\"}")) {
            mvc.perform(patch(url).session(superAdmin).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch(url).session(superAdmin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PENDING\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING"));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(patch(url).session(superAdmin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        }
        mvc.perform(patch(url).session(superAdmin).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PENDING\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("from REJECTED to PENDING")));
        assertThat(jdbc.queryForObject("select status from job_applications where id = ?", String.class, application))
                .isEqualTo("REJECTED");
    }

    @Test
    void concurrentReservationsRespectCapacityAndCancellationIsIdempotent() throws Exception {
        long event = idOf(mvc.perform(get("/api/sport_events")).andReturn(), true);
        String request = "{\"eventId\":" + event + ",\"quantity\":40}";
        var pool = Executors.newFixedThreadPool(2);
        var simultaneous = new CountDownLatch(1);
        Callable<MvcResult> reserve = () -> {
            simultaneous.await();
            return mvc.perform(post("/api/bookings/reservations").session(resident(false)).contentType(MediaType.APPLICATION_JSON).content(request)).andReturn();
        };
        long booking;
        try {
            var first = pool.submit(reserve);
            var second = pool.submit(reserve);
            simultaneous.countDown();
            var results = List.of(first.get(), second.get());
            assertThat(results.stream().map(result -> result.getResponse().getStatus()).toList())
                    .containsExactlyInAnyOrder(201, 409);
            booking = idOf(results.stream().filter(result -> result.getResponse().getStatus() == 201).findFirst().orElseThrow(), false);
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(get("/api/sport_events/" + event)).andExpect(jsonPath("$.availableTickets").value(10));
        mvc.perform(get("/api/bookings/mine").session(resident(false))).andExpect(jsonPath("$[0].quantity").value(40))
                .andExpect(jsonPath("$[0].unitPrice").value(40)).andExpect(jsonPath("$[0].status").value("PENDING"));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/bookings/" + booking + "/cancel").session(resident(false))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELLED"));
        }
        mvc.perform(get("/api/sport_events/" + event)).andExpect(jsonPath("$.availableTickets").value(50));
        assertThat(jdbc.queryForObject("select reserved_tickets from " + SCHEMA + ".sport_events where id = ?", Integer.class, event))
                .isZero();
    }

    @Test
    void uploadsRetrievesAndSubmitsASampleCv() throws Exception {
        byte[] contents = "%PDF-1.4\n% Fictional test CV\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        var file = new MockMultipartFile("file", "sample-cv.pdf", "application/pdf", contents);
        long cv = idOf(mvc.perform(multipart("/api/cvs/upload").file(file).session(resident(false)).param("title", "Fictional CV"))
                .andExpect(status().isCreated()).andReturn(), false);
        mvc.perform(get("/api/cvs/" + cv + "/file").session(resident(false))).andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff")).andExpect(content().bytes(contents));
        assertThat(uploads.resolve(jdbc.queryForObject("select storage_path from " + SCHEMA + ".cvs where id = ?", String.class, cv)))
                .exists();
        long job = idOf(mvc.perform(get("/api/jobs")).andReturn(), true);
        String body = """
                {"jobId":%d,"cvId":%d,"coverNote":"Sample portfolio attached"}
                """.formatted(job, cv);
        long application = idOf(mvc.perform(post("/api/job_applications/submissions").session(resident(false)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING")).andReturn(), false);
        mvc.perform(post("/api/job_applications/submissions").session(resident(false)).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
        var reviewer = registerAccount();
        provisionRole(reviewer, 5);
        mvc.perform(patch("/api/job_applications/" + application + "/status").session(reviewer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk());
        mvc.perform(patch("/api/job_applications/" + application + "/status").session(reviewer)
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isConflict());
        String review = "/api/cvs/" + cv + "/review";
        var admin = registerAccount();
        provisionAdmin(admin);
        mvc.perform(get(review).session(admin)).andExpect(status().isForbidden());
        mvc.perform(get(review).session(reviewer)).andExpect(status().isOk()).andExpect(content().bytes(contents));
        mvc.perform(get("/api/job_applications/mine").session(resident(false))).andExpect(jsonPath("$[0].status").value("ACCEPTED"))
                .andExpect(jsonPath("$[0].coverNote").value("Sample portfolio attached"));
        assertThat(jdbc.queryForObject("select c_v_id from " + SCHEMA + ".job_applications where id = ?", Long.class, application))
                .isEqualTo(cv);
    }

    @Test
    void publishingAndUnpublishingChangesThePublicNewsFeed() throws Exception {
        long company = idOf(mvc.perform(get("/api/companies")).andReturn(), true);
        String payload = """
                {"companyId":%d,"title":"Workflow test announcement","body":"Fictional update","category":"ANNOUNCEMENT","published":false}
                """.formatted(company);
        long news = idOf(mvc.perform(post("/api/business_news").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated()).andReturn(), false);
        mvc.perform(get("/api/business_news")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Workflow test announcement"))));
        mvc.perform(put("/api/business_news/" + news).contentType(MediaType.APPLICATION_JSON).content(payload.replace("false", "true")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.publishedAt").isNotEmpty());
        mvc.perform(get("/api/business_news")).andExpect(content().string(org.hamcrest.Matchers.containsString("Workflow test announcement")));
        mvc.perform(put("/api/business_news/" + news).contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.published").value(false));
    }

    @Test
    void studentCvsCanBeRenamedReplacedAndDeletedByTheirOwner() throws Exception {
        MockHttpSession second = resident(true);
        byte[] original = "%PDF-1.4\n% Original\n".getBytes(StandardCharsets.US_ASCII);
        byte[] replacement = "%PDF-1.4\n% Replacement\n".getBytes(StandardCharsets.US_ASCII);
        long cv = idOf(mvc.perform(multipart("/api/cvs/upload")
                .file(new MockMultipartFile("file", "student.pdf", "application/pdf", original)).session(second).param("title", "Student PDF"))
                .andExpect(status().isCreated()).andReturn(), false);
        String fileUrl = "/api/cvs/" + cv + "/file";
        String editUrl = "/api/cvs/mine/" + cv;
        mvc.perform(get(fileUrl).session(resident(false))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cvs/" + cv)).andExpect(status().isNotFound());
        mvc.perform(delete(editUrl).session(resident(false))).andExpect(status().isNotFound());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, editUrl).session(second).param("title", "Renamed CV"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Renamed CV"));
        mvc.perform(get(fileUrl).session(second)).andExpect(status().isOk()).andExpect(content().bytes(original));
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, editUrl)
                .file(new MockMultipartFile("file", "replacement.pdf", "application/pdf", replacement)).session(second).param("title", "Updated student PDF"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated student PDF"));
        mvc.perform(get(fileUrl).session(second)).andExpect(status().isOk()).andExpect(content().bytes(replacement));
        mvc.perform(delete(editUrl).session(second)).andExpect(status().isNoContent());
        mvc.perform(get(fileUrl).session(second)).andExpect(status().isNotFound());
    }

    @Test
    void favouritesAreIdempotentStudentScopedAndAudited() throws Exception {
        long place = idOf(mvc.perform(get("/api/tourism_places")).andReturn(), true);
        MockHttpSession second = resident(true);
        String route = "/api/favourites/tourism/" + place;
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(route).session(second)).andExpect(status().isNoContent());
        }
        mvc.perform(get("/api/favourites").session(resident(false))).andExpect(content().json("[]"));
        mvc.perform(get("/api/favourites").session(second)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].module").value("tourism")).andExpect(jsonPath("$[0].recordId").value(place));
        mvc.perform(delete(route).session(second)).andExpect(status().isNoContent());
        mvc.perform(get("/api/favourites").session(second)).andExpect(content().json("[]"));
        var auditor = registerAccount();
        provisionAdmin(auditor);
        mvc.perform(get("/api/audit_history").session(auditor)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.resource == 'favourites')].operation")
                        .value(org.hamcrest.Matchers.containsInAnyOrder("INSERT", "DELETE")));
    }

    @Test
    void migrationSchedulesCompatibleLegacyEventsWithoutChangingTheirPublishedTime() {
        String schema = SCHEMA + "_legacy";
        // Simulate an invalid price originally accepted by the pre-Flyway schema.
        var old = Flyway.configure().dataSource(flyway.getConfiguration().getDataSource())
                .schemas(schema).defaultSchema(schema).locations("classpath:db/migration", "classpath:db/fixtures").placeholders(Map.of("demo-enabled", "true")).target("5").load();
        old.migrate();
        jdbc.update("insert into " + schema + ".sport_events(title,description,event_date,ticket_price,venue_id) "
                + "select 'Legacy scheduled fixture','',timestamp '2099-01-02 10:00:00',10,venue_id from "
                + schema + ".sport_events limit 1");
        jdbc.update("insert into " + schema + ".sport_events(title,description,event_date,ticket_price,venue_id) "
                + "select 'Legacy conflicting fixture','',event_date,10,venue_id from " + schema
                + ".sport_events where title = 'Legacy scheduled fixture'");
        jdbc.execute("alter table " + schema + ".sport_events drop constraint event_price_check");
        jdbc.update("insert into " + schema + ".sport_events(title,description,event_date,ticket_price,venue_id) "
                + "select 'Legacy invalid price','',timestamp '2099-01-04 10:00:00',-1,venue_id from "
                + schema + ".sport_events limit 1");
        jdbc.execute("alter table " + schema + ".sport_events add constraint event_price_check "
                + "check (ticket_price >= 0 and ticket_price < 'Infinity'::float8) not valid");
        Flyway.configure().dataSource(flyway.getConfiguration().getDataSource())
                .schemas(schema).defaultSchema(schema).locations("classpath:db/migration", "classpath:db/fixtures").placeholders(Map.of("demo-enabled", "true")).load().migrate();
        assertThat(jdbc.queryForObject("select e.event_date = s.starts_at and e.ticket_capacity = 0 from " + schema
                + ".sport_events e join " + schema + ".venue_slots s on s.id = e.slot_id where e.title = 'Legacy scheduled fixture'",
                Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select slot_id is null from " + schema
                + ".sport_events where title = 'Legacy conflicting fixture'", Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select slot_id is null and ticket_price = -1 from " + schema
                + ".sport_events where title = 'Legacy invalid price'", Boolean.class)).isTrue();
    }

    @Test
    void demoAnalyticsReportsOnlySeededAggregateCountsAndDisabledCollectionWritesNothing() throws Exception {
        mvc.perform(get("/api/atlas-visits/collection")).andExpect(jsonPath("$.enabled").value(false));
        long before = jdbc.queryForObject("select count(*) from atlas_visits where not synthetic", Long.class);
        mvc.perform(post("/api/atlas-visits").cookie(new Cookie("atlas-consent", "v1.111"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"page\":\"HOME\"}"))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from atlas_visits where not synthetic", Long.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from atlas_visits where synthetic", Long.class)).isEqualTo(82);
        mvc.perform(get("/api/atlas-visits/report").param("from", "2026-11-01").param("to", "2026-11-14"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/atlas-visits/report").param("from", "2020-01-01").param("to", "2020-01-01"))
                .andExpect(jsonPath("$.total").value(0)).andExpect(jsonPath("$.days").isEmpty());
    }

    @Test
    void isolatedVisitCollectorRequiresCurrentAnalyticsConsent() throws Exception {
        var analytics = new com.smartcity.service.AtlasAnalyticsService(jdbc, true);
        var isolated = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(
                new com.smartcity.controller.AtlasAnalyticsController(analytics)).build();
        long before = jdbc.queryForObject("select count(*) from atlas_visits where not synthetic", Long.class);
        String endpoint = "/api/atlas-visits";
        String body = "{\"page\":\"CITY\"}";
        isolated.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        isolated.perform(post(endpoint).cookie(new Cookie("atlas-consent", "v1.101"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        isolated.perform(post(endpoint).cookie(new Cookie("atlas-consent", "v1.010"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());
        isolated.perform(post(endpoint).cookie(new Cookie("atlas-consent", "v1.000"))
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select count(*) from atlas_visits where not synthetic", Long.class))
                .isEqualTo(before + 1);
        assertThat(jdbc.queryForObject("select count(*) from atlas_visits where not synthetic and country is not null", Long.class))
                .isZero();
        mvc.perform(get("/api/atlas-visits/report")).andExpect(jsonPath("$.total").value(before + 1));
    }

    @Test
    void realStudentRegistrationSignInAndSignOutUseDatabaseAccounts() throws Exception {
        String email = "student-" + UUID.randomUUID() + "@example.test";
        String registration = """
                {"name":"Student Entered Name","email":"%s","password":"a long test password","student":true}
                """.formatted(email);
        var created = mvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.student").value(true))
                .andExpect(jsonPath("$.admin").value(false)).andReturn();
        mvc.perform(get("/api/cvs/mine").session((MockHttpSession) created.getRequest().getSession(false)))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        String hash = jdbc.queryForObject("select password_hash from userses where email = ?", String.class, email);
        assertThat(hash).isNotBlank().doesNotContain("a long test password");
        String credentials = """
                {"email":"%s","password":"a long test password"}
                """.formatted(email);
        var signedIn = mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Student Entered Name")).andReturn();
        MockHttpSession session = (MockHttpSession) signedIn.getRequest().getSession(false);
        mvc.perform(post("/api/account/signout").session(session)).andExpect(status().isNoContent());
        mvc.perform(get("/api/account")).andExpect(status().isUnauthorized());
    }

    @Test
    void profileChangesAndPasswordRotationUseTheSignedInAccount() throws Exception {
        String original = "profile-" + UUID.randomUUID() + "@example.test";
        String updated = "update-" + UUID.randomUUID() + "@example.test";
        var registered = mvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Before","email":"%s","password":"original long password","student":true}
                """.formatted(original))).andExpect(status().isCreated()).andReturn();
        MockHttpSession session = (MockHttpSession) registered.getRequest().getSession(false);
        var signedIn = mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"original long password"}
                """.formatted(original))).andExpect(status().isOk()).andReturn();
        MockHttpSession otherSession = (MockHttpSession) signedIn.getRequest().getSession(false);
        mvc.perform(put("/api/account").session(session).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Updated name","email":"%s","student":false,"phone":"1234","birthday":"1990-01-01"}
                """.formatted(original))).andExpect(status().isOk()).andExpect(jsonPath("$.student").value(false));
        mvc.perform(get("/api/cvs/mine").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/account").session(session)).andExpect(jsonPath("$.phone").value("1234"))
                .andExpect(jsonPath("$.name").value("Updated name")).andExpect(jsonPath("$.birthday").value("1990-01-01"));
        mvc.perform(put("/api/account/password").session(session).contentType(MediaType.APPLICATION_JSON).content("""
                {"currentPassword":"wrong","newPassword":"replacement password"}
                """)).andExpect(status().isForbidden());
        var rotated = mvc.perform(put("/api/account/password").session(session).contentType(MediaType.APPLICATION_JSON).content("""
                {"currentPassword":"original long password","newPassword":"replacement password"}
                """)).andExpect(status().isOk()).andReturn();
        mvc.perform(get("/api/account").session(otherSession)).andExpect(status().isUnauthorized());
        session = (MockHttpSession) rotated.getRequest().getSession(false);
        var changed = mvc.perform(put("/api/account").session(session).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Updated name","email":"%s","student":true,"currentPassword":"replacement password"}
                """.formatted(updated))).andExpect(status().isOk()).andExpect(jsonPath("$.student").value(true))
                .andExpect(jsonPath("$.email").value(updated)).andReturn();
        mvc.perform(get("/api/cvs/mine").session((MockHttpSession) changed.getRequest().getSession(false)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"original long password"}
                """.formatted(updated))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"replacement password"}
                """.formatted(updated))).andExpect(status().isOk());
    }

    @Test
    void resetIsPrivateExpiresAndCanOnlyBeUsedOnce() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String unknown = UUID.randomUUID() + "@example.test";
        String original = "original password";
        String replacement = "replacement password";
        var account = mvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Reset fixture", "email", email, "password", original))))
                .andExpect(status().isCreated()).andReturn();
        var oldSession = (MockHttpSession) account.getRequest().getSession(false);
        Long user = principal(oldSession).id();

        String receipt = resetRequest(email);
        assertThat(resetRequest(unknown)).isEqualTo(receipt);
        assertThat(resetInbox.take(unknown)).isNull();
        String expired = resetInbox.take(email);
        assertThat(expired).isNotNull();
        assertThat(receipt.contains(expired)).isFalse();

        var stored = jdbc.queryForMap("select id, token_value from tokens where reset_user_id = ?", user);
        String hash = (String) stored.get("token_value");
        assertThat(hash.matches("[a-f0-9]{64}") && !hash.equals(expired)).isTrue();
        mvc.perform(get("/api/tokens/" + stored.get("id"))).andExpect(status().isNotFound());
        jdbc.update("update tokens set creation_date = now() - interval '2 hours', "
                + "expiration_date_time = now() - interval '1 hour' where reset_user_id = ?", user);
        mvc.perform(resetConfirmation(expired, replacement)).andExpect(status().isBadRequest());

        resetRequest(email);
        String valid = resetInbox.take(email);
        resetRequest(email);
        String outstanding = resetInbox.take(email);
        String tampered = (valid.startsWith("A") ? "B" : "A") + valid.substring(1);
        mvc.perform(resetConfirmation(tampered, replacement)).andExpect(status().isBadRequest());
        mvc.perform(resetConfirmation(valid, "short")).andExpect(status().isBadRequest());
        mvc.perform(resetConfirmation(valid, replacement)).andExpect(status().isNoContent());
        mvc.perform(resetConfirmation(valid, replacement)).andExpect(status().isBadRequest());
        mvc.perform(resetConfirmation(outstanding, replacement)).andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from tokens where reset_user_id = ?", Long.class, user)).isZero();
        mvc.perform(get("/api/account").session(oldSession)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", original)))).andExpect(status().isUnauthorized());
        var signedIn = mvc.perform(post("/api/account/signin").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", replacement))))
                .andExpect(status().isOk()).andReturn();

        resetRequest(email);
        String stale = resetInbox.take(email);
        mvc.perform(put("/api/account/password").session((MockHttpSession) signedIn.getRequest().getSession(false))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                Map.of("currentPassword", replacement, "newPassword", "signed-in password change"))))
                .andExpect(status().isOk());
        mvc.perform(resetConfirmation(stale, replacement)).andExpect(status().isBadRequest());
    }

    private String resetRequest(String email) throws Exception {
        return mvc.perform(post("/api/account/password-reset").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
    }

    private org.springframework.test.web.servlet.RequestBuilder resetConfirmation(String token, String password) throws Exception {
        return post("/api/account/password-reset/confirm").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("token", token, "newPassword", password)));
    }

    @Test
    void studentRecordsPersistAcrossReadsAndRejectLinkedDeletion() throws Exception {
        long cv = jdbc.queryForObject("""
                insert into cvs(title, description, last_update, file_type, storage_server, storage_path, file_name, file_extension)
                values ('Admin fixture', '', now(), 'application/pdf', 'local', 'admin.pdf', 'admin.pdf', 'pdf')
                returning id
                """, Long.class);
        long institution = idOf(mvc.perform(get("/api/educational_institutions")).andReturn(), true);
        String url = "/api/studentses";
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                .content("{\"studentID\":-1}")).andExpect(status().isBadRequest());
        long id = idOf(mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("studentID", 930001, "CVId", cv,
                                "cvsIds", List.of(cv), "educationalInstitutionId", institution))))
                .andExpect(status().isCreated()).andReturn(), false);
        mvc.perform(get(url)).andExpect(jsonPath("$[?(@.studentID == 930001)].id").value(org.hamcrest.Matchers.hasItem((int) id)));
        mvc.perform(get(url + "/" + id)).andExpect(jsonPath("$.educationalInstitutionId").value(institution));
        mvc.perform(put(url + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentID\":930002}"))
                .andExpect(status().isOk());
        mvc.perform(get(url + "/" + id)).andExpect(jsonPath("$.studentID").value(930002))
                .andExpect(jsonPath("$.CVId").value(cv)).andExpect(jsonPath("$.cvsIds[0]").value(cv));
        mvc.perform(delete(url + "/" + id)).andExpect(status().isNoContent());
        mvc.perform(get(url + "/" + id)).andExpect(status().isNotFound());
        Long linked = jdbc.queryForObject("select students_id from userses where user_code = ?",
                Long.class, "casablanca-demo-student");
        mvc.perform(delete(url + "/" + linked)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This student record is linked to a user account."));
        mvc.perform(get(url + "/" + linked)).andExpect(status().isOk());
    }

    @Test
    void auditHistorySupportsBoundedNonoverlappingPages() throws Exception {
        var auditor = registerAccount();
        provisionAdmin(auditor);
        var complete = json.readTree(mvc.perform(get("/api/audit_history").session(auditor).param("limit", "4"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(complete.size()).isEqualTo(4);
        var next = json.readTree(mvc.perform(get("/api/audit_history").session(auditor).param("limit", "2").param("offset", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
        assertThat(next.size()).isEqualTo(2);
        assertThat(next.get(0).path("id")).isEqualTo(complete.get(2).path("id"));
        assertThat(next.get(1).path("id")).isEqualTo(complete.get(3).path("id"));
        mvc.perform(get("/api/audit_history").session(auditor).param("query", "CITIES").param("operation", "INSERT").param("limit", "15"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].resource").value("cities"))
                .andExpect(jsonPath("$[0].operation").value("INSERT"));
        mvc.perform(get("/api/audit_history").session(auditor).param("query", "no-matching-activity-query").param("limit", "30"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/audit_history").session(auditor).param("limit", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/audit_history").session(auditor).param("offset", "-1")).andExpect(status().isBadRequest());
    }

    @Test
    void publicSearchUsesStrategiesAndFiltersAtlasRecords() throws Exception {
        mvc.perform(get("/api/search").param("q", "waterfront walk").param("city", "casablanca").param("module", "tourism")
                        .param("category", "Outdoors"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].module").value("tourism"));
        mvc.perform(get("/api/search").param("q", "waterfront").param("city", "rabat"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/search").param("q", "Basketball").param("module", "sports")
                        .param("city", "Casablanca").param("category", "Sport event"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].module").value("sports"));
        mvc.perform(get("/api/search").param("q", "Basketball").param("module", "sports").param("category", "Culture"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void jobReviewAndListingChangesAreScopedToTheAssignedEmployer() throws Exception {
        MockMvc secure = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        var admin = registerAccount();
        var owner = registerAccount();
        var other = registerAccount();
        var superAdmin = registerAccount();
        provisionAdmin(admin);
        provisionRole(other, 4);
        provisionRole(superAdmin, 5);
        String grant = "/api/admin-users/" + principal(owner).id() + "/grant-employer";
        secure.perform(post(grant).session(admin).with(csrf())).andExpect(status().isForbidden());
        long company = idOf(secure.perform(get("/api/companies")).andReturn(), true);
        secure.perform(post(grant).session(superAdmin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("companyId", company))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.employer").value(true))
                .andExpect(jsonPath("$.employerCompanyId").value(company));
        String body = """
                {"title":"Employer-owned job","description":"Test","industry":"Technology",
                 "employmentType":"Full-time","salary":3000}
                """;
        long directlyPosted = idOf(secure.perform(post("/api/jobs").session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.companyId").value(company)).andReturn(), false);
        secure.perform(delete("/api/jobs/" + directlyPosted).session(owner).with(csrf()))
                .andExpect(status().isNoContent());
        var wrongCompany = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(body);
        wrongCompany.put("companyId", company + 1);
        secure.perform(post("/api/jobs").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(wrongCompany.toString()))
                .andExpect(status().isBadRequest());
        var assignedBody = (com.fasterxml.jackson.databind.node.ObjectNode) json.readTree(body);
        assignedBody.put("employerId", principal(owner).id());
        long job = idOf(secure.perform(post("/api/jobs").session(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(assignedBody.toString()))
                .andExpect(status().isCreated()).andReturn(), false);
        String jobUrl = "/api/jobs/" + job;
        secure.perform(get(jobUrl)).andExpect(status().isOk()).andExpect(jsonPath("$.employerId").doesNotExist());
        secure.perform(get("/api/jobs/manage").session(owner)).andExpect(jsonPath("$[0]").value(job));
        secure.perform(put(jobUrl).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        secure.perform(delete(jobUrl).session(other).with(csrf())).andExpect(status().isForbidden());
        secure.perform(put(jobUrl).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("Employer-owned job", "Updated listing")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated listing"));
        long otherJob = idOf(secure.perform(post("/api/jobs").session(other).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn(), false);
        secure.perform(delete("/api/jobs/" + otherJob).session(other).with(csrf()))
                .andExpect(status().isNoContent());

        var applicant = registerAccount(true);
        byte[] bytes = "%PDF-1.4\n% Employer test CV\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        long cv = idOf(mvc.perform(multipart("/api/cvs/upload")
                        .file(new MockMultipartFile("file", "employer-test.pdf", "application/pdf", bytes)).session(applicant)
                        .param("title", "Employer test CV")).andExpect(status().isCreated()).andReturn(), false);
        String submission = json.writeValueAsString(Map.of("jobId", job, "cvId", cv));
        long application = idOf(secure.perform(post("/api/job_applications/submissions").session(applicant).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(submission))
                .andExpect(status().isCreated()).andReturn(), false);
        String applicationUrl = "/api/job_applications/" + application;
        String reviewUrl = "/api/cvs/" + cv + "/review";
        String decision = "{\"status\":\"ACCEPTED\"}";
        secure.perform(get("/api/job_applications").session(admin)).andExpect(status().isForbidden());
        secure.perform(get("/api/job_applications").session(other)).andExpect(content().json("[]"));
        secure.perform(get("/api/job_applications").session(owner)).andExpect(jsonPath("$[0].id").value(application))
                .andExpect(jsonPath("$[0].applicantName").value("Account"));
        secure.perform(get(applicationUrl).session(other)).andExpect(status().isForbidden());
        secure.perform(get(reviewUrl).session(admin)).andExpect(status().isForbidden());
        secure.perform(get(reviewUrl).session(other)).andExpect(status().isNotFound());
        secure.perform(get(reviewUrl).session(owner)).andExpect(status().isOk()).andExpect(content().bytes(bytes));
        secure.perform(get(reviewUrl).session(superAdmin)).andExpect(status().isOk());
        for (var denied : List.of(admin, other, applicant)) {
            secure.perform(patch(applicationUrl + "/status").session(denied).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(decision))
                    .andExpect(status().isForbidden());
        }
        secure.perform(get(applicationUrl).session(superAdmin)).andExpect(jsonPath("$.status").value("PENDING"));
        secure.perform(patch(applicationUrl + "/status").session(owner).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(decision))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACCEPTED"));
        secure.perform(get("/api/job_applications/mine").session(applicant))
                .andExpect(jsonPath("$[?(@.id == " + application + ")].status").value(org.hamcrest.Matchers.contains("ACCEPTED")));
        secure.perform(patch(jobUrl + "/close").session(superAdmin).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.closed").value(true));
        secure.perform(post("/api/job_applications/submissions").session(applicant).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(submission))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.detail").value("This job is closed to applications."));
        secure.perform(get("/api/audit_history").session(admin).param("query", "job_applications"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void roleGrantsRequireAnAuthorisedAccount() throws Exception {
        MockHttpSession first = registerAccount();
        MockHttpSession second = registerAccount();
        mvc.perform(get("/api/admin-users").session(second)).andExpect(status().isForbidden());
        provisionAdmin(first);
        Long target = principal(second).id();
        mvc.perform(post("/api/admin-users/" + target + "/grant").session(second)).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin-users/" + target + "/grant").session(first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(true));
        mvc.perform(get("/api/account").session(second)).andExpect(jsonPath("$.admin").value(true));

        long event = idOf(mvc.perform(get("/api/sport_events")).andReturn(), true);
        long booking = idOf(mvc.perform(post("/api/bookings/reservations").session(resident(false))
                .contentType(MediaType.APPLICATION_JSON).content("{\"eventId\":"+event+",\"quantity\":2}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("PENDING")).andReturn(), false);
        String path = "/api/bookings/" + booking;
        mvc.perform(get("/api/bookings").session(second)).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + booking + ")].bookerName")
                        .value(org.hamcrest.Matchers.contains("Demo Resident")))
                .andExpect(jsonPath("$[?(@.id == " + booking + ")].bookerEmail")
                        .value(org.hamcrest.Matchers.contains("resident@example.invalid")));
        mvc.perform(get("/api/bookings/mine").session(resident(false))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookerEmail").doesNotExist());
        mvc.perform(post(path + "/admin-confirm").session(resident(false))).andExpect(status().isForbidden());
        mvc.perform(post(path + "/admin-confirm").session(second))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(get("/api/sport_events/" + event)).andExpect(jsonPath("$.availableTickets").value(48));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(path + "/admin-cancel").session(second))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        }
        mvc.perform(get("/api/sport_events/" + event)).andExpect(jsonPath("$.availableTickets").value(50));
        mvc.perform(post(path + "/admin-confirm").session(second)).andExpect(status().isConflict());
    }

    @Test
    void productionChainProtectsCatalogueWritesPrivateFilesAndAdminApis() throws Exception {
        MockMvc secure = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        secure.perform(get("/api/cities").secure(true)).andExpect(status().isOk())
                .andExpect(header().exists("Strict-Transport-Security"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("https://tile.openstreetmap.org"),
                        org.hamcrest.Matchers.containsString("https://tiles.openfreemap.org"))));
        secure.perform(get("/api/search").param("q", "Basketball")).andExpect(status().isOk());
        secure.perform(get("/assets/leaflet/leaflet.js")).andExpect(status().isOk());
        secure.perform(get("/.env")).andExpect(status().isUnauthorized());
        secure.perform(get("/assets/private-cv.pdf")).andExpect(status().isUnauthorized());
        secure.perform(get("/backup.sql")).andExpect(status().isUnauthorized());
        secure.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        secure.perform(get("/api/cvs/mine")).andExpect(status().isUnauthorized());
        secure.perform(get("/api/atlas-visits/report")).andExpect(status().isUnauthorized());
        secure.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        String email = UUID.randomUUID() + "@example.test";
        String original = "original secured password";
        var first = securedStudent(secure, email, original);
        var second = securedStudent(secure, UUID.randomUUID() + "@example.test", original);
        assertThat(jdbc.queryForObject("select password_hash from userses where id = ?", String.class, principal(first).id()))
                .startsWith("{pbkdf2}");
        secure.perform(get("/api/account").session(first)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.passwordHash").doesNotExist());
        secure.perform(get("/api/studentses").session(first)).andExpect(status().isForbidden());
        secure.perform(post("/api/business_news").session(first).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        secure.perform(post("/api/account/bootstrap-admin").session(first).with(csrf()))
                .andExpect(status().isForbidden());
        secure.perform(post("/api/account/signout").session(first)).andExpect(status().isForbidden());

        byte[] pdf = "%PDF-1.4\n".getBytes(StandardCharsets.US_ASCII);
        for (var bad : List.of(new MockMultipartFile("file", "../bad.pdf", "application/pdf", pdf),
                new MockMultipartFile("file", "fake.pdf", "application/pdf", "fake".getBytes(StandardCharsets.US_ASCII)),
                new MockMultipartFile("file", "bad.pdf", "text/html", pdf),
                new MockMultipartFile("file", "large.pdf", "application/pdf", new byte[5 * 1024 * 1024 + 1]))) {
            secure.perform(multipart("/api/cvs/upload").file(bad).param("title", "Sample")
                    .session(first).with(csrf())).andExpect(status().isBadRequest());
        }
        long cv = idOf(secure.perform(multipart("/api/cvs/upload")
                        .file(new MockMultipartFile("file", "private.pdf", "application/pdf", pdf))
                        .param("title", "<b>plain text</b>").session(first).with(csrf()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.storagePath").doesNotExist()).andReturn(), false);
        secure.perform(get("/api/cvs/" + cv + "/file").session(first)).andExpect(status().isOk())
                .andExpect(content().bytes(pdf));
        secure.perform(get("/api/cvs/" + cv + "/file").session(second)).andExpect(status().isNotFound());
        secure.perform(delete("/api/cvs/mine/" + cv).session(second).with(csrf())).andExpect(status().isNotFound());
        secure.perform(get("/api/cvs/mine").session(second)).andExpect(content().json("[]"));
        secure.perform(get("/api/job_applications").session(second)).andExpect(status().isForbidden());
        long event = idOf(secure.perform(get("/api/sport_events")).andExpect(status().isOk()).andReturn(), true);
        long booking = idOf(secure.perform(post("/api/bookings/reservations").session(first).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("eventId", event, "quantity", 1))))
                .andExpect(status().isCreated()).andReturn(), false);
        secure.perform(get("/api/bookings/mine").session(first)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(booking));
        secure.perform(get("/api/bookings/mine").session(second)).andExpect(status().isOk())
                .andExpect(content().json("[]"));
        secure.perform(post("/api/bookings/" + booking + "/cancel").session(second).with(csrf()))
                .andExpect(status().isNotFound());
        secure.perform(post("/api/bookings/" + booking + "/cancel").session(first).with(csrf()))
                .andExpect(status().isOk());

        provisionAdmin(first);
        secure.perform(get("/api/studentses").session(first)).andExpect(status().isOk());
        secure.perform(get("/api/atlas-visits/report").session(first)).andExpect(status().isOk());
        secure.perform(get("/api/tokens").session(first)).andExpect(status().isForbidden());
        secure.perform(get("/api/online_sessions").session(first)).andExpect(status().isForbidden());
        secure.perform(post("/api/tourism_places").session(first).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("name", "x".repeat(256)))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("name")));
        secure.perform(get("/api/cvs/-1/file").session(first)).andExpect(status().isBadRequest());

        secure.perform(post("/api/account/password-reset").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isAccepted());
        String token = resetInbox.take(email);
        assertThat(token).isNotNull();
        secure.perform(resetConfirmation(token, "changed securely")).andExpect(status().isForbidden());
        secure.perform(post("/api/account/password-reset/confirm").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("token", token, "newPassword", "changed securely"))))
                .andExpect(status().isNoContent());
        secure.perform(get("/api/account").session(first)).andExpect(status().isUnauthorized());
        secure.perform(post("/api/account/signin").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("email", email, "password", "changed securely"))))
                .andExpect(status().isOk());
    }

    @Test
    void resetRequestsUseSameRateLimitAndReceiptForKnownAndUnknownAccounts() throws Exception {
        MockMvc secure = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        String email = UUID.randomUUID() + "@example.test";
        securedStudent(secure, email, "test secured password");
        String receipt = null;
        for (int i = 0; i < 6; i++) {
            String body = json.writeValueAsString(Map.of("email", i == 0 ? email : "unknown@example.test"));
            var response = secure.perform(post("/api/account/password-reset").with(csrf())
                            .with(request -> { request.setRemoteAddr("192.0.2.10"); return request; })
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
            if (receipt == null) receipt = response;
            assertThat(response).isEqualTo(receipt);
        }
        secure.perform(post("/api/account/password-reset").with(csrf())
                        .with(request -> { request.setRemoteAddr("192.0.2.10"); return request; })
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        assertThat(resetInbox.take(email)).isNotNull();
    }

    @Test
    void tabsSharingOneCookieKeepSeparateAccountsAndSignOutIndependently() throws Exception {
        MockMvc secure = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        String header = com.smartcity.security.TabSecurityContextRepository.TAB_HEADER;
        String firstTab = "a".repeat(32);
        String secondTab = "b".repeat(32);
        String firstEmail = UUID.randomUUID() + "@example.test";
        String secondEmail = UUID.randomUUID() + "@example.test";
        var session = new MockHttpSession();
        for (var account : Map.of(firstTab, firstEmail, secondTab, secondEmail).entrySet()) {
            secure.perform(post("/api/account/register").session(session).header(header, account.getKey()).with(csrf())
                            .with(request -> { request.setRemoteAddr("192.0.2.21"); return request; })
                            .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                    Map.of("name", "Tab account", "email", account.getValue(), "password", "tab account password"))))
                    .andExpect(status().isCreated());
        }
        secure.perform(get("/api/account").session(session).header(header, firstTab))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(firstEmail));
        secure.perform(get("/api/account").session(session).header(header, secondTab))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(secondEmail));
        secure.perform(get("/api/account").session(session)).andExpect(status().isUnauthorized());
        secure.perform(get("/api/account").session(session).header(header, "invalid")).andExpect(status().isUnauthorized());
        secure.perform(post("/api/account/signout").session(session).header(header, secondTab).with(csrf()))
                .andExpect(status().isNoContent());
        secure.perform(get("/api/account").session(session).header(header, secondTab)).andExpect(status().isUnauthorized());
        secure.perform(get("/api/account").session(session).header(header, firstTab))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(firstEmail));
    }

    private MockHttpSession securedStudent(MockMvc secure, String email, String password) throws Exception {
        var csrfResponse = secure.perform(get("/api/account/csrf")).andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession) csrfResponse.getRequest().getSession(false);
        var fields = json.readTree(csrfResponse.getResponse().getContentAsByteArray());
        var created = secure.perform(post("/api/account/register").session(session)
                        .header(fields.get("headerName").asText(), fields.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                                Map.of("name", "Security fixture", "email", email, "password", password, "student", true))))
                .andExpect(status().isCreated()).andReturn();
        return (MockHttpSession) created.getRequest().getSession(false);
    }

    private com.smartcity.security.AccountPrincipal principal(MockHttpSession session) {
        var context = (org.springframework.security.core.context.SecurityContext) session.getAttribute(
                org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        return (com.smartcity.security.AccountPrincipal) context.getAuthentication().getPrincipal();
    }

    private void provisionRole(MockHttpSession session, int role) {
        jdbc.update("insert into users_roles(users_id, roles) values (?, ?)", principal(session).id(), role);
    }

    private void provisionAdmin(MockHttpSession session) {
        Long user = principal(session).id();
        Long admin = jdbc.queryForObject("insert into admins(adminid, authorization_level) values (?,1) returning id",
                Long.class, user);
        jdbc.update("update userses set admin_id = ? where id = ?", admin, user);
    }

    private MockHttpSession registerAccount() throws Exception {
        return registerAccount(false);
    }

    private MockHttpSession registerAccount(boolean student) throws Exception {
        var result = mvc.perform(post("/api/account/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Account","email":"%s@example.test","password":"test account password","student":%s}
                        """.formatted(UUID.randomUUID(), student))).andExpect(status().isCreated()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private MockHttpSession resident(boolean second) {
        Long id = jdbc.queryForObject("select id from userses where user_code = ?", Long.class,
                second ? "casablanca-demo-student" : "casablanca-demo-resident");
        var session = new MockHttpSession();
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        var principal = new com.smartcity.security.AccountPrincipal(id, 0);
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                .authenticated(principal, null, List.of()));
        session.setAttribute(org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        return session;
    }

    private long idOf(MvcResult result, boolean first) throws Exception {
        JsonNode body = json.readTree(result.getResponse().getContentAsByteArray());
        return (first ? body.get(0) : body).required("id").longValue();
    }
}
