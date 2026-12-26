package com.gms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openqa.selenium.support.ui.ExpectedConditions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.openqa.selenium.By;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIfSystemProperty(named = "civicflow.e2e", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:civicflow_browser;DB_CLOSE_DELAY=-1",
    "server.servlet.session.cookie.secure=false",
    "GMS_ADMIN_PASSWORD="
})
class CivicflowBrowserTest {
    private static final String PASSWORD = "BrowserTest123";
    private static final By ROWS = By.cssSelector("tbody tr");
    private static final By DETAILS = By.cssSelector("[aria-label='Grievance details']");
    private final String username = "qa-" + UUID.randomUUID();
    private ChromeDriver browser;
    private WebDriverWait wait;
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder encoder;

    @DynamicPropertySource
    static void serveProductionBuild(DynamicPropertyRegistry registry) {
        Path dist = Path.of("..", "dist", "gms").toAbsolutePath().normalize();
        if (!Files.isRegularFile(dist.resolve("index.html"))) {
            throw new IllegalStateException("Run npm run build from the repository root first.");
        }
        registry.add("spring.web.resources.static-locations", () -> dist.toUri().toString());
    }

    @BeforeEach
    void startBrowser() {
        var options = new ChromeOptions().addArguments("--headless=new", "--window-size=1440,1100",
            "--disable-dev-shm-usage");
        browser = new ChromeDriver(options);
        wait = new WebDriverWait(browser, Duration.ofSeconds(12));
        browser.get("http://127.0.0.1:" + port + "/index.html");
    }

    @AfterEach
    void stopBrowser() {
        if (browser != null) browser.quit();
    }

    private void fill(String field, String value) {
        var input = wait.until(elementToBeClickable(By.name(field)));
        input.clear();
        input.sendKeys(value);
    }

    private void click(String label) {
        wait.until(elementToBeClickable(By.xpath("//button[normalize-space(.)='" + label + "']"))).click();
    }

    private void signIn() {
        fill("username", username);
        fill("password", PASSWORD);
        click("Sign in");
        wait.until(visibilityOfElementLocated(By.name("area")));
    }

    private void capture(String name) throws Exception {
        Path directory = Files.createDirectories(Path.of("target", "screenshots"));
        Files.write(directory.resolve(name + ".png"), browser.getScreenshotAs(OutputType.BYTES));
    }

    @Test
    void citizenCanRegisterSubmitAndDeleteTheOpenTicket() throws Exception {
        click("New citizen? Register");
        fill("username", username);
        fill("fullName", "Sample Citizen");
        fill("email", "citizen@example.test");
        fill("password", PASSWORD);
        click("Create account");
        wait.until(visibilityOfElementLocated(By.cssSelector("[role=status]")));
        signIn();
        fill("area", "Roads");
        new Select(browser.findElement(By.name("dept"))).selectByVisibleText("Roads");
        fill("phone", "0000000000");
        fill("desc", "Streetlight needs repair");
        click("Submit grievance");
        wait.until(numberOfElementsToBe(ROWS, 1));
        click("Details");
        wait.until(visibilityOfElementLocated(DETAILS));
        assertThat(browser.findElement(DETAILS).getText()).contains("Grievance submitted");
        click("Edit");
        wait.until(visibilityOfElementLocated(By.xpath("//h2[.='Edit grievance']")));
        click("Delete");
        wait.until(alertIsPresent()).accept();
        wait.until(numberOfElementsToBe(ROWS, 0));
        wait.until(invisibilityOfElementLocated(DETAILS));
        assertThat(browser.findElement(By.name("desc")).getDomProperty("value")).isEmpty();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM complaints c JOIN accounts a ON c.user_id=a.id "
            + "WHERE a.username=?", Integer.class, username)).isZero();
        capture("after-delete");
    }

    @Test
    void statusButtonsMatchTheFilterAndVisibleRows() throws Exception {
        db.update("INSERT INTO accounts(username,password,role) VALUES(?,?,'USER')",
            username, encoder.encode(PASSWORD));
        String[] statuses = {"Pending", "In progress", "Resolved", "Closed"};
        String[] issues = {"Broken streetlight", "Pothole on Market Road", "Blocked drain", "Faded crossing"};
        for (int i = 0; i < statuses.length; i++) {
            db.update("INSERT INTO complaints(description,management_type,department_type,phone_number,status,user_id)"
                + " SELECT ?,'Roads','Public works','0000000000',?,id FROM accounts WHERE username=?",
                issues[i], statuses[i], username);
        }
        signIn();
        wait.until(numberOfElementsToBe(ROWS, 4));
        capture("all-statuses");
        for (String status : statuses) {
            var button = browser.findElement(By.cssSelector("[data-filter='" + status + "']"));
            assertThat(button.findElement(By.tagName("strong")).getText()).isEqualTo("1");
            button.click();
            wait.until(textToBe(By.cssSelector("tbody .status"), status));
            assertThat(browser.findElements(ROWS)).hasSize(1);
            var filter = new Select(browser.findElement(By.cssSelector("[aria-label='Filter status']")));
            assertThat(filter.getFirstSelectedOption().getText()).isEqualTo(status);
        }
        browser.findElement(By.cssSelector("[data-filter='All']")).click();
        wait.until(numberOfElementsToBe(ROWS, 4));
        browser.findElement(By.cssSelector("[aria-label='Search grievances']")).sendKeys("MARKET");
        wait.until(numberOfElementsToBe(ROWS, 1));
        assertThat(browser.findElement(By.cssSelector("[data-filter='Pending'] strong")).getText()).isEqualTo("0");
        assertThat(browser.findElement(By.cssSelector("[data-filter='In progress'] strong")).getText()).isEqualTo("1");
        capture("search-results");
    }

    @Test
    void officerWorksOnlyTheirQueueAndAdminReviewsHistory() throws Exception {
        String hash = encoder.encode(PASSWORD);
        db.update("INSERT INTO accounts(username,password,role,role_type) VALUES(?,?,'MANAGER','Water supply')",
            "water.team",hash);
        db.update("INSERT INTO accounts(username,password,role) VALUES(?,?,'ADMIN')","reviewer",hash);
        db.update("INSERT INTO accounts(username,password,role) VALUES(?,?,'USER')",username,hash);
        for (String department : new String[]{"Water supply","Sanitation"}) {
            db.update("INSERT INTO complaints(description,management_type,department_type,phone_number,status,user_id)"
                + " SELECT ?,'Repair',?,'0000000000','Pending',id FROM accounts WHERE username=?",
                department.equals("Water supply") ? "Leaking pipe on Market Road" : "Missed bin collection",
                department,username);
        }
        fill("username","water.team");
        fill("password",PASSWORD);
        click("Sign in");
        wait.until(numberOfElementsToBe(ROWS,1));
        assertThat(browser.findElement(ROWS).getText()).contains("Leaking pipe").doesNotContain("Missed bin");
        assertThat(browser.findElement(By.tagName("aside")).getText()).doesNotContain("Officer log");
        click("Analytics");
        wait.until(visibilityOfElementLocated(By.xpath("//h2[.='Grievances by department']")));
        click("Grievances");
        wait.until(numberOfElementsToBe(ROWS,1));
        click("Details");
        fill("activityNote","Pipe repaired and pressure checked");
        click("Resolved");
        wait.until(textToBe(By.cssSelector("tbody .status"),"Resolved"));
        capture("water-officer");
        click("Sign out");
        fill("username","reviewer");
        fill("password",PASSWORD);
        click("Sign in");
        wait.until(elementToBeClickable(By.xpath("//button[normalize-space(.)='Refresh']")));
        click("Officer log");
        wait.until(visibilityOfElementLocated(By.cssSelector(".auditSearch")));
        wait.until(textToBePresentInElementLocated(By.tagName("tbody"), "Pending → Resolved"));
        assertThat(browser.findElement(By.tagName("tbody")).getText())
            .contains("water.team","Water supply","Signed out","UI · Analytics")
            .doesNotContain("Pipe repaired and pressure checked");
        capture("administrator-log");
    }
}
