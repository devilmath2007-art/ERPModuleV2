package jin.boot.erp.security;

import java.nio.charset.StandardCharsets;import java.security.MessageDigest;import java.util.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

@Service
public class ChatbotUsePolicy {
 public static final String CODE="CHATBOT_USE";
 // One statement gives a consistent assignment + change-history snapshot.
 static final String SQL="SELECT A.ID,A.USERNAME,A.ROLE,P.PERMISSION_ID AS MASTER_ID,AP.ID AS ASSIGNMENT_ID,(SELECT COUNT(*) FROM ERP_AUDIT_LOG L WHERE L.DOMAIN='ACCOUNT' AND L.ACTION='PERMISSIONS' AND L.TARGET_ID=A.ID AND SUBSTR(L.SUMMARY,1,12)='CHATBOT_USE|') AS ACCESS_CHANGES FROM ACCOUNT A LEFT JOIN PERMISSIONS P ON P.PERMISSION_CODE='CHATBOT_USE' LEFT JOIN ACCOUNT_PERMISSION AP ON AP.ACCOUNT_ID=A.ID AND AP.PERMISSION_ID=P.PERMISSION_ID WHERE A.USERNAME=? AND A.ENABLED=1 AND A.REGISTRATION_PENDING=0";
 private final JdbcTemplate db;private final ChatbotSessions sessions;
 public record Access(long id,String username,String role,Long master,Long assignment,boolean allowed,String revision){}
 public static class Invalidated extends ResponseStatusException {
  public Invalidated(org.springframework.http.HttpStatus status){super(status,"Chatbot permission requires revalidation");}
 }
 public ChatbotUsePolicy(JdbcTemplate db,ChatbotSessions sessions){this.db=db;this.sessions=sessions;}
 public Access snapshot(String username){
  var rows=db.queryForList(SQL,username);if(rows.size()!=1)throw new AccessDeniedException("Chatbot account unavailable");var r=rows.getFirst();
  long id=((Number)r.get("ID")).longValue();String role=r.get("ROLE").toString();Long master=number(r.get("MASTER_ID")),assignment=number(r.get("ASSIGNMENT_ID"));
  String revision=hash(List.of(id,role,Objects.toString(master,"-"),Objects.toString(assignment,"-"),((Number)r.get("ACCESS_CHANGES")).longValue()));
  return new Access(id,r.get("USERNAME").toString(),role,master,assignment,Set.of("DEVELOPER","OPERATOR").contains(role)&&assignment!=null&&master!=null,revision);
 }
 public Access manager(){var auth=SecurityContextHolder.getContext().getAuthentication();if(auth==null||!auth.isAuthenticated()||auth.getAuthorities().stream().noneMatch(a->a.getAuthority().equals("ROLE_DEVELOPER")))throw new AccessDeniedException("Chatbot administrator required");var a=snapshot(auth.getName());if(!a.role().equals("DEVELOPER"))throw new AccessDeniedException("Chatbot administrator changed");return a;}
 public Access require(HttpSession session){
  var auth=SecurityContextHolder.getContext().getAuthentication();
  try{
   if(auth==null||!auth.isAuthenticated()||auth.getAuthorities().stream().noneMatch(a->Set.of("ROLE_DEVELOPER","ROLE_OPERATOR").contains(a.getAuthority())))throw new AccessDeniedException("Chatbot use denied");
   var access=snapshot(auth.getName());if(!access.allowed())throw new AccessDeniedException("Chatbot use denied");sessions.bind(auth.getName(),session,access.revision());return access;
  }catch(org.springframework.dao.DataAccessException unavailable){ChatbotSessions.clear(session);throw new Invalidated(SERVICE_UNAVAILABLE);}
  catch(AccessDeniedException denied){ChatbotSessions.clear(session);throw denied;}
  catch(ResponseStatusException changed){ChatbotSessions.clear(session);throw changed;}
 }
 public Map<String,Object> view(Authentication auth){
  try{if(auth!=null&&auth.isAuthenticated()){var a=snapshot(auth.getName());return Map.of("allowed",a.allowed(),"revision",a.revision());}}catch(RuntimeException unavailable){/* chatbot alone fails closed */}
  return Map.of("allowed",false,"revision","unavailable");
 }
 public static String hash(Object value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(new tools.jackson.databind.ObjectMapper().writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private Long number(Object value){return value==null?null:((Number)value).longValue();}
}
