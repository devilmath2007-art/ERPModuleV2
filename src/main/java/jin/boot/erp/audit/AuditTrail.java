package jin.boot.erp.audit;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import static jin.boot.erp.audit.AuditEntry.*;

@Component
@ConditionalOnProperty(name="erp.audit.enabled", havingValue="true", matchIfMissing=true)
public class AuditTrail {
    public static final String REQUEST_ID=AuditTrail.class.getName()+".requestId";
    private final AuditStore store; private final JdbcTemplate jdbc;
    private final AtomicLong failures=new AtomicLong();
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(AuditTrail.class);
    public AuditTrail(AuditStore store,JdbcTemplate jdbc){this.store=store;this.jdbc=jdbc;}
    public Long actor(Authentication authentication) {
        if(authentication==null||!authentication.isAuthenticated()||authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)return null;
        try {return jdbc.query("SELECT ID FROM ACCOUNT WHERE USERNAME=?",(rs,n)->rs.getLong(1),authentication.getName()).stream().findFirst().orElse(null);}
        catch(RuntimeException unavailable){return null;}
    }
    public void success(Domain domain,Action action,Long target){success(domain,action,target,null);}
    public void success(Domain domain,Action action,Long target,Long count) {
        var event=create(actor(SecurityContextHolder.getContext().getAuthentication()),domain,action,target,Result.SUCCESS,Reason.NONE,count);
        if(TransactionSynchronizationManager.isActualTransactionActive() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){write(event);}});
        } else write(event);
    }
    public void outcome(Long actor,Domain domain,Action action,Result result,Reason reason) {write(create(actor,domain,action,null,result,reason,null));}
    private AuditEntry create(Long actor,Domain domain,Action action,Long target,Result result,Reason reason,Long count) {
        String requestId=null;
        if(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) requestId=(String)attributes.getRequest().getAttribute(REQUEST_ID);
        if(requestId==null)requestId=UUID.randomUUID().toString();
        return new AuditEntry(UUID.randomUUID().toString(),OffsetDateTime.now(ZoneOffset.UTC),actor,domain,action,target,result,reason,requestId,count);
    }
    private void write(AuditEntry event) {
        try{store.append(event);}catch(RuntimeException unavailable){failures.incrementAndGet();log.warn("Audit append unavailable; event omitted (no payload logged)");}
    }
    public long failureCount(){return failures.get();}
}
