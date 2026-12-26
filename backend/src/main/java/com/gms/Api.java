package com.gms;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import jakarta.servlet.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.web.csrf.CsrfToken;
@RestController
@RequestMapping("/api")
class Api implements CommandLineRunner {
 final JdbcTemplate db; final PasswordEncoder encoder;
 @Value("${GMS_ADMIN_PASSWORD:}") String adminPassword;
 final CaseRouting routing;
 Api(JdbcTemplate db,PasswordEncoder encoder,CaseRouting routing){this.routing=routing;this.db=db;this.encoder=encoder;}
 record Account(long id,String username,String password,String role,String roleType){}
 record Login(String username,String password,String roleType){}
 record Registration(String username,String password,String fullName,String email){}
 record Complaint(long id,String description,String managementType,String departmentType,String phoneNumber,String status,long userId,
                  String assignee, java.time.Instant startedAt,java.time.Instant dueAt,
                  java.time.Instant resolvedAt,String resolvedBy,int escalation){
   Complaint(long id,String description,String managementType,String departmentType,String phoneNumber,String status,long userId){
     this(id,description,managementType,departmentType,phoneNumber,status,userId,null,null,null,null,null,0);
   }
 }
 static java.time.Instant instant(java.sql.ResultSet rs,String name)throws java.sql.SQLException{
   var ts=rs.getTimestamp(name);return ts==null?null:ts.toInstant();
 }
 record FeedbackInput(String message,int rating){}
 static ResponseStatusException bad(){return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid input");}
 static ResponseStatusException forbidden(){return new ResponseStatusException(HttpStatus.FORBIDDEN);}
 static String required(String s,int max){if(s==null||s.isBlank()||s.length()>max)throw bad();return s.trim();}
 static String password(String s){if(s==null||s.length()<8||s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)throw bad();return s;}
 public void run(String... args){if(!adminPassword.isBlank()&&find("admin")==null)db.update("INSERT INTO accounts(username,password,role) VALUES(?,?,?)","admin",encoder.encode(bootstrapPassword()),"ADMIN");}
 String bootstrapPassword(){try{return password(adminPassword);}catch(ResponseStatusException e){throw new IllegalStateException("GMS_ADMIN_PASSWORD must contain at least 8 characters and at most 72 UTF-8 bytes");}}
 @PostMapping("/auth/portal") Map<String,Object> portal(@RequestBody Login input,HttpServletRequest req){var a=find(input.username);if(a==null||input.password==null||!encoder.matches(input.password,a.password))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials");return login(new Login(input.username,input.password,a.roleType),a.role,req);}
 @PostMapping("/auth/password") @Transactional public void changePassword(@RequestBody Map<String,String> input,HttpServletRequest req){var a=current(req);if(input.get("current")==null||!encoder.matches(input.get("current"),a.password))throw forbidden();db.update("UPDATE accounts SET password=? WHERE id=?",encoder.encode(password(input.get("next"))),a.id);audit(a,"Password changed",null);req.getSession().invalidate();}
 Account find(String name){return db.query("SELECT * FROM accounts WHERE username=?",(r,i)->new Account(r.getLong("id"),r.getString("username"),r.getString("password"),r.getString("role"),r.getString("role_type")),name).stream().findFirst().orElse(null);}
 Account current(HttpServletRequest req){var s=req.getSession(false);if(s==null||!(s.getAttribute("username") instanceof String u))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);var a=find(u);if(a==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);return a;}
 Account role(HttpServletRequest req,String role){var a=current(req);if(!a.role.equals(role))throw forbidden();return a;}
 Map<String,Object> profile(Account a){return Map.of("id",a.id,"username",a.username,"role",a.role,"roleType",Objects.toString(a.roleType,""));}
 @GetMapping("/auth/csrf") Map<String,String> csrf(CsrfToken token){return Map.of("token",token.getToken());}
 Map<String,Object> login(Login input,String role,HttpServletRequest req){var a=find(input.username);if(a==null||input.password==null||!encoder.matches(input.password,a.password)||!a.role.equals(role)||("MANAGER".equals(role)&&!Objects.equals(a.roleType,input.roleType)))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);var old=req.getSession(false);if(old!=null)old.invalidate();audit(a,"Signed in",null);req.getSession(true).setAttribute("username",a.username);return profile(a);}
 @PostMapping("/auth/login") Map<String,Object> userLogin(@RequestBody Login l,HttpServletRequest r){return login(l,"USER",r);}
 @PostMapping("/auth/admin/login") Map<String,Object> adminLogin(@RequestBody Login l,HttpServletRequest r){return login(l,"ADMIN",r);}
 @PostMapping("/management/login") Map<String,Object> managerLogin(@RequestBody Login l,HttpServletRequest r){var p=login(l,"MANAGER",r);return Map.of("success",true,"message","Logged in","data",p);}
 @GetMapping("/auth/me") Map<String,Object> me(HttpServletRequest r){return profile(current(r));}
 @PostMapping("/auth/logout") void logout(HttpServletRequest r){var s=r.getSession(false);if(s!=null){if(s.getAttribute("username") instanceof String u)audit(find(u),"Signed out",null);s.invalidate();}}
 @PostMapping("/auth/register") Map<String,Boolean> register(@RequestBody Registration x){try{db.update("INSERT INTO accounts(username,password,full_name,email,role) VALUES(?,?,?,?,?)",required(x.username,100),encoder.encode(password(x.password)),required(x.fullName,200),required(x.email,254),"USER");}catch(org.springframework.dao.DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT);}return Map.of("success",true);}
 @PostMapping("/management/add") Map<String,Boolean> add(@RequestBody Login x,HttpServletRequest r){role(r,"ADMIN");try{db.update("INSERT INTO accounts(username,password,role,role_type) VALUES(?,?,?,?)",required(x.username,100),encoder.encode(password(x.password)),"MANAGER",required(x.roleType,100));}catch(org.springframework.dao.DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT);}return Map.of("success",true);}
 List<Complaint> complaints(String sql,Object... args){return db.query(sql,(r,i)->new Complaint(r.getLong("id"),r.getString("description"),r.getString("management_type"),r.getString("department_type"),r.getString("phone_number"),r.getString("status"),r.getLong("user_id"),
   r.getString("assignee"),instant(r,"started_at"),instant(r,"due_at"),instant(r,"resolved_at"),r.getString("resolved_by"),r.getInt("escalation")),args);}
 Complaint one(long id){return complaints("SELECT * FROM complaints WHERE id=?",id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
 @GetMapping("/complaints/user/{id}") List<Complaint> userComplaints(@PathVariable long id,HttpServletRequest r){var a=role(r,"USER");if(a.id!=id)throw forbidden();return complaints("SELECT * FROM complaints WHERE user_id=? ORDER BY id DESC",id);}
 @PostMapping("/complaints") @org.springframework.transaction.annotation.Transactional public Complaint create(@RequestBody Complaint c,@RequestParam long userId,HttpServletRequest r){var a=role(r,"USER");if(a.id!=userId)throw forbidden();var key=new org.springframework.jdbc.support.GeneratedKeyHolder();db.update(con->{var p=con.prepareStatement("INSERT INTO complaints(description,management_type,department_type,phone_number,status,user_id) VALUES(?,?,?,?,?,?)",new String[]{"id"});p.setString(1,required(c.description,4000));p.setString(2,required(c.managementType,100));p.setString(3,department(c.departmentType));p.setString(4,required(c.phoneNumber,30));p.setString(5,"Pending");p.setLong(6,a.id);return p;},key);long id=Objects.requireNonNull(key.getKey()).longValue();routing.start(id,c.departmentType.trim(),java.time.Instant.now());log(id,a,"Grievance submitted");return one(id);}
 @PutMapping("/complaints/{id}") @Transactional public Complaint update(@PathVariable long id,@RequestParam long userId,@RequestBody Complaint c,HttpServletRequest r){var a=role(r,"USER");if(a.id!=userId)throw forbidden();lockCase(id);var previous=one(id);int n=db.update("UPDATE complaints SET description=?,management_type=?,department_type=?,phone_number=? WHERE id=? AND user_id=? AND status='Pending'",required(c.description,4000),required(c.managementType,100),department(c.departmentType),required(c.phoneNumber,30),id,a.id);if(n==0)throw forbidden();if(!previous.departmentType.equals(c.departmentType.trim()))routing.reroute(id,c.departmentType.trim());return one(id);}
 @DeleteMapping("/complaints/{id}") void delete(@PathVariable long id,@RequestParam long userId,HttpServletRequest r){var a=role(r,"USER");if(a.id!=userId||db.update("DELETE FROM complaints WHERE id=? AND user_id=? AND status='Pending'",id,a.id)==0)throw forbidden();}
 @GetMapping("/complaints/all") List<Complaint> all(HttpServletRequest r){role(r,"ADMIN");return complaints("SELECT * FROM complaints ORDER BY id DESC");}
 @GetMapping("/complaints/count") Long count(HttpServletRequest r){role(r,"ADMIN");return db.queryForObject("SELECT COUNT(*) FROM complaints",Long.class);}
 @GetMapping("/complaints/count/{status}") Long countStatus(@PathVariable String status,HttpServletRequest r){role(r,"ADMIN");return db.queryForObject("SELECT COUNT(*) FROM complaints WHERE LOWER(status)=?",Long.class,status.toLowerCase(Locale.ROOT));}
 @GetMapping("/management/complaints") List<Complaint> manager(@RequestParam(required=false) String roleType,HttpServletRequest r){var a=role(r,"MANAGER");audit(a,"Queue viewed",null);return complaints("SELECT * FROM complaints WHERE department_type=? ORDER BY id DESC",a.roleType);}
 @PutMapping("/complaints/{id}/status")
 @Transactional public Complaint resolve(@PathVariable long id,@RequestParam String status,HttpServletRequest r){
   var a=role(r,"MANAGER");
   if(!"Resolved".equals(status))throw bad();lockCase(id);canWork(a,one(id));
   if(db.update("UPDATE complaints SET status=? WHERE id=? AND department_type=? AND status='Pending'",status,id,a.roleType)==0)throw forbidden();
   finish(id,a);log(id,a,"Pending → Resolved");
   audit(a,"Pending → Resolved",id);
   return one(id);
 }
 @GetMapping("/complaints/{id}/activity") @Transactional public List<Map<String,Object>> activity(@PathVariable long id,HttpServletRequest r){current(r);lockCase(id);var actor=access(id,r);audit(actor,"Details viewed",id);return db.query("SELECT actor,message,created_at FROM grievance_activity WHERE complaint_id=? ORDER BY id",(rs,i)->Map.of("actor",rs.getString("actor"),"message",rs.getString("message"),"createdAt",rs.getTimestamp("created_at").toInstant().toString()),id);}

 void lockCase(long id){
   if(db.queryForList("SELECT id FROM complaints WHERE id=? FOR UPDATE",Long.class,id).isEmpty())
     throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 }

 void audit(Account actor,String action,Long ticket){
   if(actor==null||!"MANAGER".equals(actor.role))return;
   db.update("INSERT INTO officer_log(officer_id,officer,department,action_name,ticket_id) VALUES(?,?,?,?,?)",
       actor.id,actor.username,actor.roleType,action,ticket);
 }

 record LogEntry(long id,String officer,String department,String action,Long ticketId,String occurredAt){}

 @GetMapping("/admin/officer-log")
 List<LogEntry> officerLog(@RequestParam(required=false) Long before,HttpServletRequest r){
   role(r,"ADMIN");
   return db.query("SELECT * FROM officer_log WHERE id < ? ORDER BY id DESC LIMIT 100",
       (rs,i)->new LogEntry(rs.getLong("id"),rs.getString("officer"),rs.getString("department"),
         rs.getString("action_name"),rs.getObject("ticket_id",Long.class),
         rs.getTimestamp("occurred_at").toInstant().toString()),
       before==null?Long.MAX_VALUE:before);
 }

 @PostMapping("/management/events")
 void clientEvent(@RequestBody Map<String,String> input,HttpServletRequest r){
   var actor=role(r,"MANAGER");
   String event=required(input.get("event"),40);
   if(!Set.of("Overview","Grievances","Updates","Analytics","Settings","CSV export").contains(event))throw bad();
   audit(actor,"UI · "+event,null);
 }

 List<String> directory(){
   Set<String> names=new TreeSet<>(List.of("Roads","Water supply","Sanitation","Electricity","Drainage","Parks"));
   names.addAll(db.queryForList("SELECT DISTINCT role_type FROM accounts WHERE role='MANAGER' AND role_type IS NOT NULL",String.class));
   return List.copyOf(names);
 }

 @GetMapping("/portal/departments")
 List<String> departments(HttpServletRequest r){current(r);return directory();}

 String department(String name){
   String value=required(name,100);
   if(!directory().contains(value))throw bad();
   return value;
 }

 Account access(long id,HttpServletRequest r){var a=current(r);var c=one(id);if(!("ADMIN".equals(a.role)||("USER".equals(a.role)&&c.userId==a.id)||("MANAGER".equals(a.role)&&Objects.equals(a.roleType,c.departmentType))))throw forbidden();return a;}
 void log(long id,Account a,String message){db.update("INSERT INTO grievance_activity(complaint_id,actor,message) VALUES(?,?,?)",id,a.username,message);}
 @PostMapping("/complaints/{id}/activity") @org.springframework.transaction.annotation.Transactional public void comment(@PathVariable long id,@RequestBody Map<String,String> input,HttpServletRequest r){current(r);lockCase(id);var a=access(id,r);canWork(a,one(id));log(id,a,required(input.get("message"),4000));audit(a,"Comment added",id);}
 @PostMapping("/complaints/{id}/transition") @org.springframework.transaction.annotation.Transactional public Complaint transition(@PathVariable long id,@RequestBody Map<String,String> input,HttpServletRequest r){current(r);lockCase(id);var a=access(id,r);var c=one(id);canWork(a,c);if("MANAGER".equals(a.role)&&!Objects.equals(c.departmentType,a.roleType))throw forbidden();String next=required(input.get("status"),20);String note=required(input.get("message"),3900);boolean staff=!a.role.equals("USER");boolean allowed=staff&&((c.status.equals("Pending")&&next.equals("In progress"))||(Set.of("Pending","In progress").contains(c.status)&&next.equals("Resolved")))||a.role.equals("USER")&&c.status.equals("Resolved")&&Set.of("Closed","Pending").contains(next);if(!allowed)throw forbidden();if(db.update("UPDATE complaints SET status=? WHERE id=? AND status=? AND department_type=?",next,id,c.status,c.departmentType)!=1)throw new ResponseStatusException(HttpStatus.CONFLICT);if("Resolved".equals(next))finish(id,a);
   if("Pending".equals(next))routing.start(id,c.departmentType,java.time.Instant.now());
   audit(a,c.status+" → "+next,id);log(id,a,c.status+" → "+next+": "+note);return one(id);}
 @GetMapping("/portal/officers") List<Map<String,Object>> officers(HttpServletRequest r){role(r,"ADMIN");return db.query("SELECT id,username,role_type,senior FROM accounts WHERE role='MANAGER' ORDER BY username",(rs,i)->Map.of("id",rs.getLong("id"),"username",rs.getString("username"),"roleType",rs.getString("role_type"),"senior",rs.getBoolean("senior")));}
 @GetMapping("/portal/updates") List<Map<String,Object>> updates(HttpServletRequest r){var a=current(r);audit(a,"Updates viewed",null);String sql="SELECT g.complaint_id,g.actor,g.message,g.created_at FROM grievance_activity g JOIN complaints c ON c.id=g.complaint_id";String tail=" ORDER BY g.id DESC LIMIT 50";var mapper=(org.springframework.jdbc.core.RowMapper<Map<String,Object>>)(rs,i)->Map.of("id",rs.getLong("complaint_id"),"actor",rs.getString("actor"),"message",rs.getString("message"),"createdAt",rs.getTimestamp("created_at").toInstant().toString());return switch(a.role){case "ADMIN"->db.query(sql+tail,mapper);case "USER"->db.query(sql+" WHERE c.user_id=?"+tail,mapper,a.id);case "MANAGER"->db.query(sql+" WHERE c.department_type=?"+tail,mapper,a.roleType);default->throw forbidden();};}
 @GetMapping("/feedback") List<Map<String,Object>> feedback(HttpServletRequest r){role(r,"ADMIN");return db.query("SELECT * FROM feedback",(rs,i)->Map.of("id",rs.getLong("id"),"userId",rs.getLong("user_id"),"message",rs.getString("message"),"rating",rs.getInt("rating"),"createdAt",rs.getTimestamp("created_at").toInstant().toString()));}
 @PostMapping("/feedback") Map<String,Boolean> feedbackAdd(@RequestBody FeedbackInput x,HttpServletRequest r){var a=role(r,"USER");if(x.rating<1||x.rating>5)throw bad();db.update("INSERT INTO feedback(user_id,message,rating) VALUES(?,?,?)",a.id,required(x.message,4000),x.rating);return Map.of("success",true);}

 void canWork(Account actor,Complaint ticket) {
   if("MANAGER".equals(actor.role) && (!ticket.departmentType.equals(actor.roleType)
     || (ticket.assignee!=null&&!actor.username.equals(ticket.assignee))))throw forbidden();
 }

 void finish(long id,Account actor) {
   db.update("UPDATE complaints SET resolved_by=?,resolved_at=CURRENT_TIMESTAMP WHERE id=?",actor.username,id);
 }

 @PostMapping("/admin/assign/{id}") @Transactional
 public Complaint assign(@PathVariable long id,@RequestBody Map<String,String> input,HttpServletRequest req){
   var admin=role(req,"ADMIN");
   lockCase(id);
   var ticket=one(id);
   var officer=find(required(input.get("username"),100));
   if(officer==null||!"MANAGER".equals(officer.role)||!ticket.departmentType.equals(officer.roleType))throw bad();
   if(!Set.of("Pending","In progress").contains(ticket.status))throw forbidden();
   db.update("UPDATE complaints SET assignee=? WHERE id=?",officer.username,id);
   routing.event(id,admin.username,"Assigned to "+officer.username);
   return one(id);
 }

 @PostMapping("/admin/senior")
 void senior(@RequestBody Map<String,String> input,HttpServletRequest req) {
   role(req,"ADMIN");
   String value=required(input.get("senior"),5);
   if(!Set.of("true","false").contains(value))throw bad();
   if(db.update("UPDATE accounts SET senior=? WHERE username=? AND role='MANAGER'",
       Boolean.parseBoolean(value),required(input.get("username"),100))!=1)throw bad();
 }
}
