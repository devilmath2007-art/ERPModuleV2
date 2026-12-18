package jin.boot.erp.security;

import java.io.IOException;
import jakarta.servlet.*;import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;

public class ChatbotUseFilter extends OncePerRequestFilter {
 public static final String VERIFIED=ChatbotUseFilter.class.getName()+".verified";
 private final ChatbotUsePolicy policy;
 public ChatbotUseFilter(ChatbotUsePolicy policy){this.policy=policy;}
 protected boolean shouldNotFilter(HttpServletRequest request){String p=request.getRequestURI().substring(request.getContextPath().length());return !(p.equals("/api/chatbot")||p.startsWith("/api/chatbot/"));}
 protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
  try{
   if(policy==null)throw new org.springframework.security.access.AccessDeniedException("Chatbot permission unavailable");
   policy.require(request.getSession(false));request.setAttribute(VERIFIED,Boolean.TRUE);
  }catch(org.springframework.web.server.ResponseStatusException denied){ChatbotSessions.clear(request.getSession(false));response.setStatus(denied.getStatusCode().value());response.setHeader("Cache-Control","no-store");response.setContentType("application/json");response.getWriter().write("{\"code\":\"CHATBOT_ACCESS_INVALIDATED\"}");return;}
  catch(org.springframework.security.access.AccessDeniedException denied){ChatbotSessions.clear(request.getSession(false));var auth=SecurityContextHolder.getContext().getAuthentication();response.setStatus(auth==null||!auth.isAuthenticated()||auth.getName().equals("anonymousUser")?401:403);response.setHeader("Cache-Control","no-store");return;}
  chain.doFilter(request,response);
 }
}
