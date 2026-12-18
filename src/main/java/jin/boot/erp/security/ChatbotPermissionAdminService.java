package jin.boot.erp.security;

import java.util.*;
import jin.boot.erp.repository.AccountRepository;
import org.springframework.context.ApplicationEventPublisher;import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service @Transactional(readOnly=true)
public class ChatbotPermissionAdminService {
 private final JdbcTemplate db;private final ChatbotUsePolicy policy;private final AccountRepository accounts;private final ChatbotPermissionAudit audit;private final ApplicationEventPublisher events;
 public record Update(Boolean enabled,String revision,String requestId){}
 public ChatbotPermissionAdminService(JdbcTemplate db,ChatbotUsePolicy policy,AccountRepository accounts,ChatbotPermissionAudit audit,ApplicationEventPublisher events){if(!audit.uses(db))throw new IllegalArgumentException("Shared chatbot audit DataSource required");this.db=db;this.policy=policy;this.accounts=accounts;this.audit=audit;this.events=events;}
 private ChatbotUsePolicy.Access target(long id){var rows=db.queryForList("SELECT USERNAME FROM ACCOUNT WHERE ID=? AND ENABLED=1 AND REGISTRATION_PENDING=0",id);if(rows.size()!=1)throw new AccessDeniedException("Chatbot target unavailable");var a=policy.snapshot(rows.getFirst().get("USERNAME").toString());if(!Set.of("DEVELOPER","OPERATOR").contains(a.role()))throw new AccessDeniedException("Chatbot target role denied");return a;}
 public Map<String,Object> get(long id){policy.manager();return view(target(id));}
 @Transactional public Map<String,Object> update(long id,Update input){
  if(input==null||input.enabled()==null||input.revision()==null||!input.revision().matches("[a-f0-9]{64}"))throw new ResponseStatusException(BAD_REQUEST,"챗봇 권한 입력을 확인하세요.");
  try{if(!UUID.fromString(input.requestId()).toString().equals(input.requestId()))throw new IllegalArgumentException();}catch(RuntimeException invalid){throw new ResponseStatusException(BAD_REQUEST,"요청 ID를 확인하세요.");}
  var initial=policy.manager();target(id);for(long account:new TreeSet<>(List.of(initial.id(),id)))accounts.findForPermissionUpdate(account).orElseThrow(()->new ResponseStatusException(CONFLICT,"계정 상태가 변경되었습니다."));
  var actor=policy.manager();if(actor.id()!=initial.id())throw new AccessDeniedException("Chatbot manager changed");var current=target(id);
  String hash=ChatbotUsePolicy.hash(List.of("CHATBOT_USE",id,input.enabled()));var old=audit.previous(input.requestId());
  if(!old.isEmpty()){var receipt=old.getFirst();String summary=receipt.get("SUMMARY").toString();if(old.size()!=1||((Number)receipt.get("ACTOR_ID")).longValue()!=actor.id()||((Number)receipt.get("TARGET_ID")).longValue()!=id||!summary.endsWith("|"+hash))throw new ResponseStatusException(CONFLICT,"요청 ID가 다른 변경에 사용되었습니다.");return view(current);}
  if(!current.revision().equals(input.revision()))throw new ResponseStatusException(CONFLICT,"챗봇 권한이 변경되었습니다. 다시 조회하세요.");
  if(current.master()==null)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"CHATBOT_USE 마이그레이션이 필요합니다.");
  Long after=current.assignment();
  if(input.enabled()&&after==null){after=Objects.requireNonNull(db.queryForObject("SELECT ACCOUNT_PERMISSION_SEQ.NEXTVAL FROM DUAL",Long.class));if(db.update("INSERT INTO ACCOUNT_PERMISSION (ID,ACCOUNT_ID,PERMISSION_ID) VALUES (?,?,?)",after,id,current.master())!=1)throw new IllegalStateException("Chatbot assignment incomplete");}
  else if(!input.enabled()&&after!=null){if(db.update("DELETE FROM ACCOUNT_PERMISSION WHERE ID=? AND ACCOUNT_ID=? AND PERMISSION_ID=?",after,id,current.master())!=1)throw new ResponseStatusException(CONFLICT,"챗봇 권한이 변경되었습니다.");after=null;}
  // No-op receipts are durable too, so retries cannot undo a later opposite operation.
  audit.append(actor.id(),id,input.enabled(),current.assignment(),after,input.requestId(),hash);
  events.publishEvent(new ChatbotUseEvents.Changed(current.username()));events.publishEvent(new PermissionEvents.Changed(current.username()));return view(target(id));
 }
 private Map<String,Object> view(ChatbotUsePolicy.Access a){return Map.of("accountId",a.id(),"enabled",a.allowed(),"revision",a.revision(),"configured",a.master()!=null);}
}
