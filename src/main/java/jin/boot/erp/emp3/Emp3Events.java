package jin.boot.erp.emp3;
import java.util.*;import java.util.concurrent.ConcurrentHashMap;
import jin.boot.erp.security.PermissionEvents;
import org.springframework.stereotype.Component;import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.event.*;
@Component
public class Emp3Events {
 public record Changed(String dataset,String username) {}
 public record GrantChanged(String dataset,String username) {}
 record Key(String username,String dataset) {}
 record Watch(String revision,long touched) {}
 final ConcurrentHashMap<Key,Watch> watches=new ConcurrentHashMap<>();final Emp3RevisionSource source;final PermissionEvents events;
 public Emp3Events(Emp3RevisionSource source,PermissionEvents events){this.source=source;this.events=events;}
 public String watch(String username,String dataset){
  var key=new Key(username,dataset);if(watches.size()>=256&&!watches.containsKey(key)){poll();if(watches.size()>=256)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"EMP3 watch limit");}
  String revision=source.snapshot(username,dataset);watches.put(key,new Watch(revision,System.currentTimeMillis()));return revision;
 }
 @Scheduled(fixedDelay=2000) public void poll(){
  var active=events.activeUsernames();long now=System.currentTimeMillis();
  watches.forEach((key,old)->{if(now-old.touched>900000||!active.contains(key.username)){watches.remove(key,old);return;}try{String latest=source.snapshot(key.username,key.dataset);if(!Objects.equals(old.revision,latest)){watches.replace(key,old,new Watch(latest,old.touched));events.invalidateEmp3(key.username);}}catch(RuntimeException unavailable){events.invalidateEmp3(key.username);watches.remove(key,old);}});
 }
 @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT) public void changed(Changed change){var active=events.activeUsernames();watches.forEach((key,old)->{if(key.dataset.equals(change.dataset)&&key.username.equals(change.username)&&active.contains(key.username))events.invalidateEmp3(key.username);});}
 // Grant changes must reach subscribers even before their first successful business context.
 @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT) public void grantChanged(GrantChanged change){
  try{events.invalidateEmp3(change.username());}catch(RuntimeException deliveryFailure){org.slf4j.LoggerFactory.getLogger(Emp3Events.class).warn("EMP3 grant notification failed after commit; DB authorization remains authoritative");}
 }
}
