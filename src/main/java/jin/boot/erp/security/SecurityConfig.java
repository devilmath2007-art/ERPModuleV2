
package jin.boot.erp.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.access.expression.WebExpressionAuthorizationManager;

@Configuration
public class SecurityConfig {
    private static boolean sseCompletion(jakarta.servlet.http.HttpServletRequest request) {
        return request.getDispatcherType() == DispatcherType.ASYNC
                && Boolean.TRUE.equals(request.getAttribute(PermissionEvents.AUTHORIZED_STREAM))
                && request.getRequestURI().equals(request.getContextPath() + "/api/auth/events")
                && request.getMethod().equals("GET");
    }

    @Bean
    @org.springframework.core.annotation.Order(0)
    public SecurityFilterChain sseCompletionChain(HttpSecurity http) throws Exception {
        // 최초 요청의 ROLE 검사로 표시된 완료 디스패치 전용이다. 여기서 Remember-Me를 다시
        // 실행하면 이미 끝난 세션/커밋된 SSE 응답에 인증 세션을 다시 저장하려고 할 수 있다.
        return http.securityMatcher(SecurityConfig::sseCompletion)
                .securityContext(context -> context.securityContextRepository(
                        new org.springframework.security.web.context.RequestAttributeSecurityContextRepository()))
                .sessionManagement(session -> session.sessionCreationPolicy(
                        org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll()).build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            org.springframework.security.core.userdetails.UserDetailsService users,
            PasswordEncoder encoder,
            org.springframework.beans.factory.ObjectProvider<jin.boot.erp.audit.AuditTrail> audits,
            org.springframework.beans.factory.ObjectProvider<PermissionEvents> events,
            org.springframework.beans.factory.ObjectProvider<ChatbotUsePolicy> chatbot,
            @Value("${ERP_REMEMBER_ME_KEY:}") String rememberMeKey
    ) throws Exception {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        http.authenticationProvider(provider);
        http.addFilterBefore(new ChatbotUseFilter(chatbot.getIfAvailable()),
                org.springframework.security.web.access.intercept.AuthorizationFilter.class);

        String key = rememberMeKey.isBlank()
                ? java.util.UUID.randomUUID().toString()
                : rememberMeKey;

        http.addFilterAfter(
                new LatestPermissionFilter(users, key),
                org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationFilter.class
        );

        if (audits.getIfAvailable() != null) {
            http.addFilterBefore(
                    new jin.boot.erp.audit.AuditRequestFilter(audits.getObject()),
                    org.springframework.security.web.csrf.CsrfFilter.class
            );
        }

        var api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");
        var unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
        var login = new LoginUrlAuthenticationEntryPoint("/login");

        http.authorizeHttpRequests(auth -> auth
                        // 최초 요청은 아래 ROLE 검사 필수. 허가된 동일 SSE의 완료 디스패치만 재검사를 생략한다.
                        .requestMatchers(SecurityConfig::sseCompletion).permitAll()
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(
                                "/login", "/register", "/css/**", "/js/**",
                                "/images/**", "/react/assets/**", "/favicon.ico"
                        ).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .requestMatchers(
                                HttpMethod.GET, "/api/auth/check-username", "/api/csrf"
                        ).permitAll()
                        .requestMatchers(
                                HttpMethod.GET, "/api/auth/me", "/api/auth/events", "/api/csrf"
                        ).hasAnyRole("DEVELOPER", "OPERATOR", "USER")
                        .requestMatchers(
                                "/api/admin/**", "/AccountPermissionsView"
                        ).hasRole("DEVELOPER")

                        // EMP3 read scope and write grants are checked by Emp3Policy.
                        // Chatbot entry: DEVELOPER or OPERATOR only; USER is denied.
                        .requestMatchers("/api/chatbot/**")
                        .access((authentication, context) -> new org.springframework.security.authorization.AuthorizationDecision(
                                Boolean.TRUE.equals(context.getRequest().getAttribute(ChatbotUseFilter.VERIFIED))
                                && authentication.get().getAuthorities().stream().anyMatch(a ->
                                java.util.Set.of("ROLE_DEVELOPER","ROLE_OPERATOR").contains(a.getAuthority()))))
                        .requestMatchers("/api/emp3/**").authenticated()

                        .requestMatchers(
                                HttpMethod.HEAD, "/api/auth/me", "/api/csrf"
                        ).hasAnyRole("DEVELOPER", "OPERATOR", "USER")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/dept/selectAll", "/api/dept/select/{deptno}", "/api/dept/check"
                        ).access(permissionAccess("DEPT_READ", true))
                        .requestMatchers(
                                HttpMethod.HEAD,
                                "/api/dept/selectAll", "/api/dept/select/{deptno}", "/api/dept/check"
                        ).access(permissionAccess("DEPT_READ", true))
                        .requestMatchers(HttpMethod.POST, "/api/dept/insert")
                        .access(permissionAccess("DEPT_CREATE", false))
                        .requestMatchers(HttpMethod.PUT, "/api/dept/update/{deptno}")
                        .access(permissionAccess("DEPT_UPDATE", false))
                        .requestMatchers(HttpMethod.DELETE, "/api/dept/delete/{deptno}")
                        .access(permissionAccess("DEPT_DELETE", false))

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/emp/selectAll", "/api/emp/select/{empno}", "/api/emp/check"
                        ).access(permissionAccess("EMP_READ", true))
                        .requestMatchers(
                                HttpMethod.HEAD,
                                "/api/emp/selectAll", "/api/emp/select/{empno}", "/api/emp/check"
                        ).access(permissionAccess("EMP_READ", true))
                        .requestMatchers(HttpMethod.POST, "/api/emp/insert")
                        .access(permissionAccess("EMP_CREATE", false))
                        .requestMatchers(HttpMethod.PUT, "/api/emp/update/{empno}")
                        .access(permissionAccess("EMP_UPDATE", false))
                        .requestMatchers(HttpMethod.DELETE, "/api/emp/delete/{empno}")
                        .access(permissionAccess("EMP_DELETE", false))

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/emp2/selectAll", "/api/emp2/select/{no}",
                                "/api/emp2/statistics"
                        ).access(permissionAccess("EMP2_READ", true))
                        .requestMatchers(
                                HttpMethod.HEAD,
                                "/api/emp2/selectAll", "/api/emp2/select/{no}",
                                "/api/emp2/statistics"
                        ).access(permissionAccess("EMP2_READ", true))
                        .requestMatchers(
                                HttpMethod.GET, "/api/analytics/emp2/distribution"
                        ).access(permissionAccess("EMP2_READ", true))
                        .requestMatchers(
                                HttpMethod.HEAD, "/api/analytics/emp2/distribution"
                        ).access(permissionAccess("EMP2_READ", true))
                        .requestMatchers("/api/analytics/**").denyAll()

                        .requestMatchers(
                                HttpMethod.POST, "/api/emp2/insert", "/api/emp2/upload"
                        ).access(permissionAccess("EMP2_CREATE", false))
                        .requestMatchers(HttpMethod.PUT, "/api/emp2/update/{no}")
                        .access(permissionAccess("EMP2_UPDATE", false))
                        .requestMatchers(HttpMethod.DELETE, "/api/emp2/delete/{no}")
                        .access(permissionAccess("EMP2_DELETE", false))

                        .requestMatchers(HttpMethod.GET, "/api/**").hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.HEAD, "/api/**").hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.POST, "/api/**").hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.PUT, "/api/**").hasRole("DEVELOPER")
                        .requestMatchers(HttpMethod.DELETE, "/api/**").hasRole("DEVELOPER")
                        .requestMatchers("/api/**").denyAll()
                        .anyRequest().authenticated()
                )
                .formLogin(form -> form
                        .loginPage("/login")
                        .defaultSuccessUrl("/", true)
                        .permitAll()
                )
                .rememberMe(remember -> remember
                        .userDetailsService(users)
                        .key(key)
                        .rememberMeParameter("remember-me")
                        .tokenValiditySeconds(14 * 24 * 60 * 60)
                )
                .logout(logout -> logout
                        .addLogoutHandler((request, response, authentication) -> {
                            var session = request.getSession(false);
                            var publisher = events.getIfAvailable();
                            if (session != null && publisher != null) {
                                publisher.closeSession(session.getId(), true);
                            }
                        })
                        .logoutSuccessUrl("/login?logout")
                )
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            // Spring Security는 Remember-Me의 접근 거부를 기본적으로 재인증으로 보낸다.
                            // 최신 DB 조회를 통과한 OPERATOR의 Permission 부족은 명시적으로 403이다.
                            if (Boolean.TRUE.equals(
                                    request.getAttribute(
                                            LatestPermissionFilter.VERIFIED_REMEMBER_OPERATOR
                                    ))) {
                                response.setStatus(403);
                            } else if (api.matches(request)) {
                                unauthorized.commence(request, response, exception);
                            } else {
                                login.commence(request, response, exception);
                            }
                        })
                );

        return http.build();
    }

    private WebExpressionAuthorizationManager permissionAccess(
            String permission,
            boolean read
    ) {
        String expression =
                "hasRole('DEVELOPER') or (hasRole('OPERATOR') and hasAuthority('"
                        + permission + "'))";

        if (read) {
            expression += " or (hasRole('USER') and hasAuthority('"
                    + permission + "'))";
        }

        return new WebExpressionAuthorizationManager(expression);
    }
}
