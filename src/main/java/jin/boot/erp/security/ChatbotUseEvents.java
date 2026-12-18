package jin.boot.erp.security;
import org.springframework.stereotype.Component;import org.springframework.transaction.event.*;
@Component public class ChatbotUseEvents {
 public record Changed(String username){}
 private final ChatbotSessions sessions;
 public ChatbotUseEvents(ChatbotSessions sessions){this.sessions=sessions;}
 @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT) public void changed(Changed change){try{sessions.invalidate(change.username());}catch(RuntimeException failure){org.slf4j.LoggerFactory.getLogger(ChatbotUseEvents.class).warn("Chatbot session cleanup failed after commit; DB permission check remains authoritative");}}
}
