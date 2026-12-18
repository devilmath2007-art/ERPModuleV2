package jin.boot.erp.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.ArrayList;
import org.springframework.security.authentication.RememberMeAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.web.filter.OncePerRequestFilter;

/** AuthorizationFilter 앞에서 현재 DB 역할·권한을 다시 확인한다. */
public class LatestPermissionFilter extends OncePerRequestFilter {
    static final String VERIFIED_REMEMBER_OPERATOR = LatestPermissionFilter.class.getName() + ".verifiedRememberOperator";
    private final UserDetailsService users;
    private final String rememberKey;
    public LatestPermissionFilter(UserDetailsService users, String rememberKey) {
        this.users = users; this.rememberKey = rememberKey;
    }
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/react/assets/") || path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/images/") || path.equals("/favicon.ico");
    }
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var old = SecurityContextHolder.getContext().getAuthentication();
        if (old != null && old.isAuthenticated() && old.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DEVELOPER") || a.getAuthority().equals("ROLE_OPERATOR") || a.getAuthority().equals("ROLE_USER"))) {
            try {
                var fresh = users.loadUserByUsername(old.getName());
                if (!fresh.isEnabled() || !fresh.isAccountNonLocked() || !fresh.isAccountNonExpired() || !fresh.isCredentialsNonExpired()) {
                    throw new UsernameNotFoundException("계정을 사용할 수 없습니다.");
                }
                var authorities = new ArrayList<org.springframework.security.core.GrantedAuthority>(fresh.getAuthorities());
                // Spring Security의 인증 수단(FACTOR_*)은 유지하되 이전 업무 권한은 재사용하지 않는다.
                old.getAuthorities().stream().filter(a -> a.getAuthority().startsWith("FACTOR_"))
                        .filter(a -> !authorities.contains(a)).forEach(authorities::add);
                org.springframework.security.authentication.AbstractAuthenticationToken updated =
                        old instanceof RememberMeAuthenticationToken
                        ? new RememberMeAuthenticationToken(rememberKey, old.getPrincipal(), authorities)
                        : UsernamePasswordAuthenticationToken.authenticated(old.getPrincipal(), null, authorities);
                updated.setDetails(old.getDetails());
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(updated);
                SecurityContextHolder.setContext(context);
                if (old instanceof RememberMeAuthenticationToken) request.setAttribute(VERIFIED_REMEMBER_OPERATOR, Boolean.TRUE);
                var session = request.getSession(false);
                if (session != null) session.setAttribute(
                        org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
                // 기존 세션을 강제 생성하지 않는다. 다음 요청에서도 항상 DB를 재검증한다.
            } catch (UsernameNotFoundException ex) {
                SecurityContextHolder.clearContext(); response.setStatus(401); return;
            } catch (org.springframework.dao.DataAccessException ex) {
                response.setStatus(503); return; // DB 오류 시 기존 authority로 우회하지 않는다.
            }
        }
        chain.doFilter(request, response);
    }
}
