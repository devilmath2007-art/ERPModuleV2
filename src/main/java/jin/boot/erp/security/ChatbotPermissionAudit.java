package jin.boot.erp.security;

import java.time.*;import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Fixed, bounded authorization metadata; no prompts, HR values, passwords or free text. */
@Repository
public class ChatbotPermissionAudit {
 private final JdbcTemplate db;
 public ChatbotPermissionAudit(JdbcTemplate db){this.db=db;}
 public boolean uses(JdbcTemplate candidate){return db==candidate;}
 public List<Map<String,Object>> previous(String key){return db.queryForList("SELECT ACTOR_ID,TARGET_ID,SUMMARY FROM ERP_AUDIT_LOG WHERE EVENT_ID=? AND DOMAIN='ACCOUNT' AND ACTION='PERMISSIONS' AND SUBSTR(SUMMARY,1,12)='CHATBOT_USE|'",key);}
 @Transactional(propagation=Propagation.MANDATORY)
 public void append(long actor,long target,boolean enabled,Long before,Long after,String key,String hash){
  if(!TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Chatbot audit requires caller transaction");
  UUID.fromString(key);if(actor<=0||target<=0||!hash.matches("[a-f0-9]{64}"))throw new IllegalArgumentException("Invalid chatbot audit");
  String summary="CHATBOT_USE|"+(enabled?"G":"R")+"|"+Objects.toString(before,"-")+"|"+Objects.toString(after,"-")+"|"+hash;
  if(summary.length()>128)throw new IllegalArgumentException("Chatbot audit length");
  int n=db.update("INSERT INTO ERP_AUDIT_LOG (ID,EVENT_ID,OCCURRED_AT,ACTOR_ID,DOMAIN,ACTION,TARGET_ID,RESULT,REASON,REQUEST_ID,SUMMARY) VALUES (ERP_AUDIT_LOG_SEQ.NEXTVAL,?,?,?,'ACCOUNT','PERMISSIONS',?,'SUCCESS','NONE',?,?)",key,OffsetDateTime.now(ZoneOffset.UTC),actor,target,key,summary);
  if(n!=1)throw new IllegalStateException("Chatbot audit incomplete");
 }
}
