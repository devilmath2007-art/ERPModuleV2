package jin.boot.erp.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Repository
public class AuditStore {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    public AuditStore(JdbcTemplate jdbc, PlatformTransactionManager manager) {
        this.jdbc=jdbc; transaction=new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setTimeout(3);
    }
    public void append(AuditEntry event) {
        transaction.executeWithoutResult(status -> {
            // UUID uniqueness is enforced in Oracle; a duplicate event is a no-op.
            jdbc.update("INSERT INTO ERP_AUDIT_LOG (ID,EVENT_ID,OCCURRED_AT,ACTOR_ID,DOMAIN,ACTION,TARGET_ID,RESULT,REASON,REQUEST_ID,SUMMARY) "
                    +"SELECT ERP_AUDIT_LOG_SEQ.NEXTVAL,?,?,?,?,?,?,?,?,?,? FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM ERP_AUDIT_LOG WHERE EVENT_ID=?)",
                    event.eventId(),event.occurredAt(),event.actorId(),event.domain().name(),event.action().name(),event.targetId(),
                    event.result().name(),event.reason().name(),event.requestId(),event.count()==null?null:"count="+event.count(),event.eventId());
        });
    }
}
