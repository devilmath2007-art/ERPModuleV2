package jin.boot.erp.security;

import java.util.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Only chatbot state is discarded; the login and EMP3 workspace are retained. */
@Component
public class ChatbotSessions {
 public static final String CONVERSATION="I01_COUNT", REVISION="CHATBOT_USE_REVISION";
 private final Map<HttpSession,String> sessions=Collections.synchronizedMap(new WeakHashMap<>());
 public static void clear(HttpSession session){if(session!=null)try{session.removeAttribute(CONVERSATION);session.removeAttribute(REVISION);}catch(IllegalStateException expired){/* already discarded */}}
 public void bind(String username,HttpSession session,String revision){
  if(session==null)return;
  synchronized(sessions){if(!sessions.containsKey(session)&&sessions.size()>=2048)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Chatbot session limit");sessions.put(session,username);}
  Object old=session.getAttribute(REVISION);
  if(old!=null&&!revision.equals(old)){clear(session);throw new ChatbotUsePolicy.Invalidated(CONFLICT);}
  if(old==null&&session.getAttribute(CONVERSATION)!=null){clear(session);throw new ChatbotUsePolicy.Invalidated(CONFLICT);}
  session.setAttribute(REVISION,revision);
 }
 public void invalidate(String username){List<HttpSession> targets; synchronized(sessions){targets=sessions.entrySet().stream().filter(e->e.getValue().equals(username)).map(Map.Entry::getKey).toList();}targets.forEach(ChatbotSessions::clear);}
}
