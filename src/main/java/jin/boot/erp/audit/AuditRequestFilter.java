package jin.boot.erp.audit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import static jin.boot.erp.audit.AuditEntry.*;

/** Wraps the security chain's login/logout/denial results once; never stores URLs or input. */
public class AuditRequestFilter extends OncePerRequestFilter {
    private final AuditTrail audit;
    public AuditRequestFilter(AuditTrail audit){this.audit=audit;}
    @Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
        request.setAttribute(AuditTrail.REQUEST_ID,UUID.randomUUID().toString());
        Long before=audit.actor(SecurityContextHolder.getContext().getAuthentication());
        try{chain.doFilter(request,response);}finally{
            String path=request.getServletPath();int status=response.getStatus();
            if(request.getMethod().equals("POST")&&path.equals("/login")) {
                boolean ok=status<400 && SecurityContextHolder.getContext().getAuthentication()!=null && SecurityContextHolder.getContext().getAuthentication().isAuthenticated()
                    && !(SecurityContextHolder.getContext().getAuthentication() instanceof org.springframework.security.authentication.AnonymousAuthenticationToken);
                audit.outcome(ok?audit.actor(SecurityContextHolder.getContext().getAuthentication()):null,Domain.AUTH,Action.LOGIN,
                        ok?Result.SUCCESS:Result.FAILURE,ok?Reason.NONE:Reason.AUTHENTICATION);
            } else if(request.getMethod().equals("POST")&&path.equals("/logout")&&status<400) {
                audit.outcome(before,Domain.AUTH,Action.LOGOUT,Result.SUCCESS,Reason.NONE);
            } else if(path.startsWith("/api/") && (status==401||status==403)) {
                audit.outcome(before,Domain.SECURITY,Action.ACCESS,Result.DENIED,status==401?Reason.AUTHENTICATION:Reason.AUTHORIZATION);
            } else if(path.startsWith("/api/") && !request.getMethod().equals("GET") && !request.getMethod().equals("HEAD") && status>=400) {
                Domain domain=path.startsWith("/api/dept/")?Domain.DEPT:path.startsWith("/api/emp/")?Domain.EMP:path.startsWith("/api/emp2/")?Domain.EMP2:Domain.ACCOUNT;
                audit.outcome(before,domain,path.equals("/api/emp2/upload")?Action.CSV_IMPORT:Action.ACCESS,Result.FAILURE,
                        status==409?Reason.CONFLICT:status>=500?Reason.DATABASE:Reason.VALIDATION);
            }
        }
    }
}
