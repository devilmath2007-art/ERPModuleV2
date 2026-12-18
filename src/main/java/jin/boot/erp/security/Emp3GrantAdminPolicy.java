package jin.boot.erp.security;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Grant administration is deliberately independent of EMP3 business authorization. */
@Component
public class Emp3GrantAdminPolicy {
    private final JdbcTemplate db;
    public record Actor(long id, String username, String role) {}
    public Emp3GrantAdminPolicy(JdbcTemplate db) { this.db=db; }
    public Actor manager() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth==null||!auth.isAuthenticated()||auth.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("ROLE_DEVELOPER")))throw denied();
        var rows=db.queryForList("SELECT ID,USERNAME,ROLE FROM ACCOUNT WHERE USERNAME=? AND ENABLED=1 AND REGISTRATION_PENDING=0",auth.getName());
        if(rows.size()!=1)throw denied();
        var actor=actor(rows.getFirst());if(!actor.role().equals("DEVELOPER"))throw denied();return actor;
    }
    public Actor target(Actor manager,long id) {
        var rows=db.queryForList("SELECT ID,USERNAME,ROLE FROM ACCOUNT WHERE ID=? AND ENABLED=1 AND REGISTRATION_PENDING=0",id);
        if(rows.size()!=1)throw denied();var target=actor(rows.getFirst());
        if(target.id()!=manager.id()&&!target.role().equals("OPERATOR"))throw denied();return target;
    }
    private Actor actor(Map<String,Object> row){return new Actor(((Number)row.get("ID")).longValue(),row.get("USERNAME").toString(),row.get("ROLE").toString());}
    private AccessDeniedException denied(){return new AccessDeniedException("EMP3 grant administration denied");}
}
