package jin.boot.erp.emp3;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Strict grant-only audit path. Existing AuditStore REQUIRES_NEW semantics are unchanged. */
@Repository
public class Emp3GrantAudit {
    private final JdbcTemplate db;
    public Emp3GrantAudit(JdbcTemplate db){this.db=db;}
    boolean uses(JdbcTemplate candidate){return db==candidate;}
    public record Change(String requestId,String hash,long actor,long target,String operation,
                         Emp3AccessGrantAdminService.Grant before,Emp3AccessGrantAdminService.Grant after,String reason) {
        public Change {
            UUID.fromString(requestId);
            if(hash==null||!hash.matches("[a-f0-9]{64}")||actor<=0||target<=0||reason==null||reason.isBlank()||reason.length()>200)throw new IllegalArgumentException("Invalid grant audit metadata");
            if(!("GRANT".equals(operation)&&before==null&&after!=null||"REVOKE".equals(operation)&&before!=null&&after==null))throw new IllegalArgumentException("Invalid grant audit images");
            var grant=after!=null?after:before;if(grant.accountId()!=target)throw new IllegalArgumentException("Grant audit target mismatch");
        }
    }
    public List<Map<String,Object>> previous(String key){
        return db.queryForList("SELECT AUDIT_ID,ACTOR_ACCOUNT_ID,TARGET_ACCOUNT_ID,REQUEST_HASH,GRANT_ID FROM ERP_EMP3_GRANT_AUDIT WHERE REQUEST_KEY=?",key);
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public long append(Change change){
        if(!TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Grant audit requires caller transaction");
        long id=Objects.requireNonNull(db.queryForObject("SELECT ERP_AUDIT_LOG_SEQ.NEXTVAL FROM DUAL",Long.class));
        var at=OffsetDateTime.now(ZoneOffset.UTC);var g=change.after()!=null?change.after():change.before();
        var mapper=new tools.jackson.databind.ObjectMapper();
        String before=change.before()==null?null:mapper.writeValueAsString(change.before());
        String after=change.after()==null?null:mapper.writeValueAsString(change.after());
        int header=db.update("INSERT INTO ERP_AUDIT_LOG (ID,EVENT_ID,OCCURRED_AT,ACTOR_ID,DOMAIN,ACTION,TARGET_ID,RESULT,REASON,REQUEST_ID,SUMMARY) VALUES (?,?,?,?,'EMP3','PERMISSIONS',?,'SUCCESS','NONE',?,'count=1')",
                id,change.requestId(),at,change.actor(),change.target(),change.requestId());
        int detail=db.update("INSERT INTO ERP_EMP3_GRANT_AUDIT (AUDIT_ID,REQUEST_KEY,REQUEST_HASH,ACTOR_ACCOUNT_ID,TARGET_ACCOUNT_ID,GRANT_ID,DATASET_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO,OPERATION,BEFORE_JSON,AFTER_JSON,REASON_TEXT,CHANGED_AT) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                id,change.requestId(),change.hash(),change.actor(),change.target(),g.id(),g.dataset(),g.capability(),g.scope(),g.organization(),java.sql.Date.valueOf(g.validFrom()),g.validTo()==null?null:java.sql.Date.valueOf(g.validTo()),change.operation(),before,after,change.reason(),at);
        if(header!=1||detail!=1)throw new IllegalStateException("Grant audit incomplete");return id;
    }
}
