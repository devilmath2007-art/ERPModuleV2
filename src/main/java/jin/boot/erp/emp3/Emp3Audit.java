package jin.boot.erp.emp3;
import java.time.*;import java.util.*;
import jin.boot.erp.audit.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
/** Sensitive responses fail closed unless durable audit append succeeds. No values/names/SQL recorded. */
@Component
public class Emp3Audit {
 private final AuditStore store;private final boolean enabled;
 public Emp3Audit(AuditStore store,@Value("${erp.audit.enabled:true}") boolean enabled){this.store=store;this.enabled=enabled;}
 public void read(long actor,long count){
  if(!enabled)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"EMP3 audit unavailable");
  String request=UUID.randomUUID().toString();if(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes){Object id=attributes.getRequest().getAttribute(AuditTrail.REQUEST_ID);if(id instanceof String s)request=s;}
  try{store.append(new AuditEntry(UUID.randomUUID().toString(),OffsetDateTime.now(ZoneOffset.UTC),actor,AuditEntry.Domain.EMP3,AuditEntry.Action.READ,null,AuditEntry.Result.SUCCESS,AuditEntry.Reason.NONE,request,count));}
  catch(RuntimeException unavailable){throw new ResponseStatusException(SERVICE_UNAVAILABLE,"EMP3 audit unavailable");}
 }
}
