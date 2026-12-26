package com.gms;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "server.servlet.session.cookie.secure=false",
    "GMS_ADMIN_PASSWORD=AdminForTests123"
})
class GrievanceApiTest {
    private static final String PASSWORD = "ExampleForTests123";
    private final String suffix = UUID.randomUUID().toString();
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        // Never pick up a developer's hosted database URL or credentials for this test.
        Integer postgresPort = Integer.getInteger("civicflow.postgres.port");
        if (postgresPort == null) {
            registry.add("spring.datasource.url", () -> "jdbc:h2:mem:civicflow_api;DB_CLOSE_DELAY=-1");
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "");
        } else {
            registry.add("spring.datasource.url", () ->
                "jdbc:postgresql://127.0.0.1:" + postgresPort + "/civicflow_test");
            registry.add("spring.datasource.username", () -> "civicflow_test");
            registry.add("spring.datasource.password", () -> "local_test_only");
        }
    }

    // Each actor keeps a separate cookie jar. All writes pass through the real HTTP filters.
    private class Client {
        private final Map<String, String> cookies = new HashMap<>();

        RequestSpecification request() {
            return given().baseUri("http://127.0.0.1").port(port).basePath("/api").cookies(cookies);
        }

        Response post(String path, Object body) {
            Response csrf = request().get("/auth/csrf");
            csrf.then().statusCode(200);
            cookies.putAll(csrf.getCookies());
            Response result = request().contentType(ContentType.JSON)
                .header("X-XSRF-TOKEN", csrf.jsonPath().getString("token")).body(body).post(path);
            cookies.putAll(result.getCookies());
            return result;
        }

        long login(String username, String password) {
            Response result = post("/auth/portal", Map.of("username", username, "password", password));
            result.then().statusCode(200).body("username", equalTo(username));
            return result.jsonPath().getLong("id");
        }
    }

    private Map<String, String> registration(String username) {
        return Map.of("username", username, "password", PASSWORD,
            "fullName", "Sample Citizen", "email", "citizen@example.test");
    }

    private long submit(Client citizen, long userId, String area) {
        Response result = citizen.post("/complaints?userId=" + userId, Map.of(
            "description", "Streetlight out", "managementType", area,
            "departmentType", "Public works", "phoneNumber", "0000000000"));
        result.then().statusCode(200).body("status", equalTo("Pending"));
        return result.jsonPath().getLong("id");
    }

    @Test
    void registrationRejectsDuplicateNamesAndInvalidInput() {
        Client visitor = new Client();
        var user = registration("user-" + suffix);
        visitor.post("/auth/register", user).then().statusCode(200);
        visitor.post("/auth/register", user).then().statusCode(409);
        visitor.post("/auth/register", registration("   ")).then().statusCode(400);
    }

    @Test
    void logoutEndsTheHttpSession() {
        Client citizen = new Client();
        String name = "logout-" + suffix;
        citizen.post("/auth/register", registration(name)).then().statusCode(200);
        citizen.login(name, PASSWORD);
        citizen.request().get("/auth/me").then().statusCode(200).body("role", equalTo("USER"));
        citizen.post("/auth/logout", Map.of()).then().statusCode(200);
        citizen.request().get("/auth/me").then().statusCode(401);
    }

    @Test
    void staffResolveAndCitizenReopensThenClosesWithMatchingDatabaseHistory() {
        String area = "roads-" + suffix;
        String officerName = "staff-" + suffix;
        String name = "owner-" + suffix;
        Client admin = new Client();
        admin.login("admin", "AdminForTests123");
        admin.post("/management/add", Map.of("username", officerName, "password", PASSWORD,
            "roleType", area)).then().statusCode(200);

        Client citizen = new Client();
        citizen.post("/auth/register", registration(name)).then().statusCode(200);
        long userId = citizen.login(name, PASSWORD);
        long ticket = submit(citizen, userId, area);
        String path = "/complaints/" + ticket;
        Client officer = new Client();
        officer.login(officerName, PASSWORD);
        officer.request().get("/management/complaints").then().statusCode(200).body("$", hasSize(1));

        String[] statuses = {"In progress", "Resolved", "Pending", "Resolved", "Closed"};
        for (String next : statuses) {
            Client actor = next.equals("Pending") || next.equals("Closed") ? citizen : officer;
            actor.post(path + "/transition", Map.of("status", next, "message", "Moving to " + next))
                .then().statusCode(200).body("status", equalTo(next));
        }
        citizen.request().get(path + "/activity").then().statusCode(200).body("$", hasSize(6));
        assertThat(db.queryForObject("SELECT status FROM complaints WHERE id = ?", String.class, ticket))
            .isEqualTo("Closed");
        assertThat(db.queryForList(
            "SELECT actor FROM grievance_activity WHERE complaint_id = ? ORDER BY id", String.class, ticket))
            .containsExactly(name, officerName, officerName, name, officerName, name);
    }
}
