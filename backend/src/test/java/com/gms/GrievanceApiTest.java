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
            "description", "Streetlight out", "managementType", "Repair",
            "departmentType", area, "phoneNumber", "0000000000"));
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

    @Test
    void departmentsAreIsolatedAndOnlyAdminsReadTheOfficerLog() {
        Client admin = new Client(), owner = new Client(), roads = new Client(), water = new Client();
        admin.login("admin", "AdminForTests123");
        String a = "road-" + suffix, b = "water-" + suffix;
        for (String area : new String[]{a,b}) {
            admin.post("/management/add", Map.of("username",area,"password",PASSWORD,"roleType",area))
                .then().statusCode(200);
        }
        roads.login(a,PASSWORD);
        water.login(b,PASSWORD);
        String username = "local-" + suffix;
        owner.post("/auth/register", registration(username)).then().statusCode(200);
        long uid = owner.login(username,PASSWORD);
        long id = submit(owner,uid,a);
        submit(owner,uid,b);
        String path = "/complaints/" + id;
        water.request().queryParam("roleType",a).get("/management/complaints").then()
            .statusCode(200).body("$",hasSize(1)).body("[0].departmentType",equalTo(b));
        water.request().get(path + "/activity").then().statusCode(403);
        water.post(path + "/activity",Map.of("message","Other department")).then().statusCode(403);
        water.post(path + "/transition",Map.of("status","Resolved","message","Other department"))
            .then().statusCode(403);
        roads.post(path + "/activity",Map.of("message","Team dispatched")).then().statusCode(200);
        roads.post(path + "/transition",Map.of("message","Fixed","status","Resolved")).then().statusCode(200);
        water.request().get("/portal/updates").then().statusCode(200).body("$",hasSize(1));
        for (Client client : new Client[]{owner,water,roads})
            client.request().get("/admin/officer-log").then().statusCode(403);
        new Client().request().get("/admin/officer-log").then().statusCode(401);
        var response=admin.request().get("/admin/officer-log");
        response.then().statusCode(200);
        assertThat(response.asString()).contains(a, "Comment added", "Pending → Resolved")
            .doesNotContain("Team dispatched", PASSWORD);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM officer_log WHERE ticket_id=? AND officer=?",Integer.class,id,b)).isZero();
    }

    @Autowired CaseRouting routing;

    @Test
    void onlyTheAssignedOfficerCanActAndEscalationIsIdempotent() {
        Client admin = new Client(), owner = new Client(), primary = new Client(), senior = new Client();
        admin.login("admin","AdminForTests123");
        String dep="works-"+suffix, first="first-"+suffix, lead="lead-"+suffix, other="other-"+suffix;
        for(String name:new String[]{first,lead,other})
            admin.post("/management/add",Map.of("username",name,"password",PASSWORD,
                "roleType",name.equals(other)?"another":dep)).then().statusCode(200);
        admin.post("/admin/senior",Map.of("username",lead,"senior","true")).then().statusCode(200);
        String user="resident-"+suffix;
        owner.post("/auth/register",registration(user)).then().statusCode(200);
        long uid=owner.login(user,PASSWORD);
        primary.login(first,PASSWORD);
        senior.login(lead,PASSWORD);
        long id=submit(owner,uid,dep);
        String claim="/admin/assign/"+id, path="/complaints/"+id;
        var input=Map.of("status","Resolved","message","Done");
        assertThat(db.queryForObject("SELECT assignee FROM complaints WHERE id=?",String.class,id)).isEqualTo(first);
        senior.post(path+"/transition",input).then().statusCode(403);
        primary.post(claim,Map.of("username",lead)).then().statusCode(403);
        admin.post(claim,Map.of("username",other)).then().statusCode(400);
        admin.post(claim,Map.of("username",lead)).then().statusCode(200).body("assignee",equalTo(lead));
        primary.post(path+"/activity",Map.of("message","Hello")).then().statusCode(403);
        admin.post(claim,Map.of("username",first)).then().statusCode(200);
        var due=db.queryForObject("SELECT due_at FROM complaints WHERE id=?",java.sql.Timestamp.class,id).toInstant();
        routing.check(due.minusMillis(1));
        assertThat(level(id)).isZero();
        routing.check(due);
        routing.check(due);
        assertThat(level(id)).isEqualTo(1);
        assertThat(db.queryForObject("SELECT assignee FROM complaints WHERE id=?",String.class,id)).isEqualTo(lead);
        routing.check(due.plusSeconds(86400));
        assertThat(level(id)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM grievance_activity WHERE complaint_id=? AND actor='CivicFlow'",Integer.class,id)).isEqualTo(2);
        senior.post(path+"/transition",input).then().statusCode(200).body("resolvedBy",equalTo(lead));
        admin.post(claim,Map.of("username",first)).then().statusCode(403);
        owner.post(path+"/transition",Map.of("status","Pending","message","Recheck"))
            .then().statusCode(200).body("escalation",equalTo(0)).body("assignee",equalTo(first));
    }

    private int level(long id) {
        return db.queryForObject("SELECT escalation FROM complaints WHERE id=?",Integer.class,id);
    }
}
