package com.gms;

import java.time.Instant;
import java.time.Duration;
import java.sql.Timestamp;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@EnableScheduling
class CaseRouting {
    private final JdbcTemplate db;
    private final Duration target;
    private final Duration grace;

    CaseRouting(JdbcTemplate db, @Value("${civicflow.sla.hours:48}") int hours,
                @Value("${civicflow.escalation.hours:24}") int graceHours) {
        if (hours < 1 || graceHours < 1) throw new IllegalArgumentException("SLA hours must be positive");
        this.db = db;
        this.target = Duration.ofHours(hours);
        this.grace = Duration.ofHours(graceHours);
    }

    private String available(String department, boolean senior) {
        return db.queryForList("""
            SELECT a.username FROM accounts a
            LEFT JOIN complaints c ON c.assignee=a.username AND c.status IN ('Pending','In progress')
            WHERE a.role='MANAGER' AND a.role_type=?
            """ + (senior ? " AND a.senior=TRUE " : " ") +
            "GROUP BY a.username,a.id,a.senior ORDER BY a.senior,COUNT(c.id),a.id LIMIT 1",
            String.class,department).stream().findFirst().orElse(null);
    }

    void start(long id,String department,Instant now) {
        db.update("""
            UPDATE complaints SET assignee=?,started_at=?,due_at=?,escalation=0,
            resolved_at=NULL,resolved_by=NULL WHERE id=?
            """,available(department,false),Timestamp.from(now),Timestamp.from(now.plus(target)),id);
    }

    void reroute(long id,String department) {
        db.update("UPDATE complaints SET assignee=?,escalation=0 WHERE id=?",
            available(department,false),id);
    }

    void event(long id,String actor,String message) {
        db.update("INSERT INTO grievance_activity(complaint_id,actor,message) VALUES(?,?,?)",id,actor,message);
    }

    @Scheduled(fixedDelayString="${civicflow.sweep.ms:60000}",initialDelay=5000)
    @Transactional
    public void sweep() { check(Instant.now()); }

    @Transactional
    public void check(Instant now) {
        // Lock and recheck active rows. Escalation and history commit together.
        var rows=db.queryForList("""
            SELECT id,department_type,due_at,assignee,escalation FROM complaints
            WHERE status IN ('Pending','In progress')
              AND (due_at IS NULL OR assignee IS NULL OR (escalation<2 AND due_at <= ?))
            ORDER BY id FOR UPDATE
            """,Timestamp.from(now));
        for (var row:rows) {
            long id=((Number)row.get("id")).longValue();
            String department=(String)row.get("department_type");
            if(row.get("due_at")==null) {start(id,department,now);continue;}
            String owner=(String)row.get("assignee");
            if(owner==null) {
                owner=available(department,false);
                if(owner!=null)db.update("UPDATE complaints SET assignee=? WHERE id=?",owner,id);
            }
            int level=((Number)row.get("escalation")).intValue();
            Instant due=db.queryForObject("SELECT due_at FROM complaints WHERE id=?",Timestamp.class,id).toInstant();
            if(now.isBefore(due)||level>=2)continue;
            boolean admin=!now.isBefore(due.plus(grace));
            if(level==1&&!admin)continue;
            String lead=admin?null:available(department,true);
            int next=lead==null?2:1;
            db.update("UPDATE complaints SET escalation=?,assignee=? WHERE id=?",next,lead==null?owner:lead,id);
            event(id,"CivicFlow",next==2?"Deadline missed · Admin review":"Deadline missed · Senior officer review");
        }
    }
}
