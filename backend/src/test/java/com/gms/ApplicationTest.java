package com.gms;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:gms_test;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class ApplicationTest {
 @Autowired MockMvc mvc;
 @Test void anonymousCannotReadComplaints() throws Exception {mvc.perform(get("/api/complaints/all")).andExpect(status().isUnauthorized());}
 @Test void anonymousCannotReadSession() throws Exception {mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());}
}
