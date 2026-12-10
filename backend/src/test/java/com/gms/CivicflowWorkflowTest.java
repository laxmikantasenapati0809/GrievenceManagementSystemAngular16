package com.gms;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(properties={"spring.datasource.url=jdbc:h2:mem:civicflowworkflow;DB_CLOSE_DELAY=-1","GMS_ADMIN_PASSWORD=TestOnlyPassword123"})
class CivicflowWorkflowTest {
 @Autowired Api api;
 @Test void lifecycle(){
 String suffix=UUID.randomUUID().toString();
 var admin=new MockHttpServletRequest();
 api.portal(new Api.Login("admin","TestOnlyPassword123",null),admin);
 String user="citizen-"+suffix, officer="officer-"+suffix, area="roads-"+suffix;
 api.register(new Api.Registration(user,"TestPassword123","Citizen","citizen@example.com"));
 api.add(new Api.Login(officer,"TestPassword123",area),admin);
 var citizen=new MockHttpServletRequest();
 long uid=((Number)api.portal(new Api.Login(user,"TestPassword123",null),citizen).get("id")).longValue();
 var ticket=api.create(new Api.Complaint(0,"Road issue",area,"Roads","1234567890",null,uid),uid,citizen);
 var staff=new MockHttpServletRequest();
 api.portal(new Api.Login(officer,"TestPassword123",null),staff);
 assertThrows(ResponseStatusException.class,()->api.transition(ticket.id(),Map.of("status","Resolved","message","Not allowed"),citizen));
 assertEquals("In progress",api.transition(ticket.id(),Map.of("status","In progress","message","Investigating"),staff).status());
 assertEquals("Resolved",api.transition(ticket.id(),Map.of("status","Resolved","message","Fixed"),staff).status());
 assertEquals("Closed",api.transition(ticket.id(),Map.of("status","Closed","message","Accepted"),citizen).status());
 assertEquals(4,api.activity(ticket.id(),citizen).size());
 var anonymous=new MockHttpServletRequest();
 assertThrows(ResponseStatusException.class,()->api.activity(ticket.id(),anonymous));
 }
}
