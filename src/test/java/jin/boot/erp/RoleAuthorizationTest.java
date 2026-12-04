package jin.boot.erp;

import jin.boot.erp.controller.*;
import jin.boot.erp.entity.*;
import jin.boot.erp.security.*;
import jin.boot.erp.service.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 실제 필터와 REST Controller를 사용하며 업무 Service는 모두 모의 객체이다. */
class RoleAuthorizationTest {
    static final String TEST_HASH = new BCryptPasswordEncoder().encode(UUID.randomUUID().toString());
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfig.class, CurrentUserController.class, CsrfController.class,
            DeptRestController.class, EmpRestController.class, Emp2RestController.class})
    static class Config {
        @Bean UserDetailsService users() { return mock(UserDetailsService.class); }
        @Bean DeptService departments() { return mock(DeptService.class); }
        @Bean EmpService employees() { return mock(EmpService.class); }
        @Bean Emp2Service scores() { return mock(Emp2Service.class); }
    }
    record ApiCase(HttpMethod method, String path, String permission, String body, int successStatus) {}
    static Stream<ApiCase> apiCases() {
        var result = new ArrayList<ApiCase>();
        String[] domains = {"dept", "emp", "emp2"};
        String[] ids = {"99", "9999", "42"};
        String[] bodies = {"{\"deptno\":99,\"dname\":\"TEST\",\"loc\":\"SEOUL\"}",
                "{\"empno\":9999,\"ename\":\"TEST\",\"deptno\":10}",
                "{\"name\":\"TEST\",\"point\":100,\"scoreDate\":\"2026-11-06T12:00:00\"}"};
        for (int i = 0; i < domains.length; i++) {
            String base = "/api/" + domains[i], code = domains[i].toUpperCase(Locale.ROOT);
            result.add(new ApiCase(HttpMethod.GET, base + "/selectAll", code + "_READ", null, 200));
            result.add(new ApiCase(HttpMethod.GET, base + "/select/" + ids[i], code + "_READ", null, 200));
            String extra = i == 2 ? "/statistics" : "/check?" + (i == 0 ? "deptno=" : "empno=") + ids[i];
            result.add(new ApiCase(HttpMethod.GET, base + extra, code + "_READ", null, 200));
            result.add(new ApiCase(HttpMethod.POST, base + "/insert", code + "_CREATE", bodies[i], 201));
            result.add(new ApiCase(HttpMethod.PUT, base + "/update/" + ids[i], code + "_UPDATE", bodies[i], 200));
            result.add(new ApiCase(HttpMethod.DELETE, base + "/delete/" + ids[i], code + "_DELETE", null, 204));
        }
        result.add(new ApiCase(HttpMethod.POST, "/api/emp2/upload", "EMP2_CREATE", null, 200));
        return result.stream();
    }
    AnnotationConfigWebApplicationContext context;
    MockMvc mvc;
    DeptService departments;
    EmpService employees;
    Emp2Service scores;
    @BeforeEach void setup() {
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(Config.class); context.refresh();
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        departments = context.getBean(DeptService.class);
        employees = context.getBean(EmpService.class);
        scores = context.getBean(Emp2Service.class);
    }
    @AfterEach void close() { context.close(); }

    UserDetails principal(String role, String... permissions) {
        var authorities = new ArrayList<String>(); authorities.add("ROLE_" + role);
        authorities.addAll(List.of(permissions));
        if(role.equals("USER")) authorities.addAll(UserReadPolicyStore.READ_CODES);
        var result = User.withUsername("role-test").password(TEST_HASH).authorities(authorities.toArray(String[]::new)).build();
        when(context.getBean(UserDetailsService.class).loadUserByUsername(result.getUsername())).thenReturn(result);
        return result;
    }
    void assertApi(ApiCase api, UserDetails principal, int expected) throws Exception {
        when(context.getBean(UserDetailsService.class).loadUserByUsername(principal.getUsername())).thenReturn(principal);
        reset(departments, employees, scores);
        when(departments.findAll()).thenReturn(List.of());
        when(departments.findById(99)).thenReturn(Optional.of(new Dept()));
        when(employees.findAll()).thenReturn(List.of());
        when(employees.findById(9999)).thenReturn(Optional.of(new Emp()));
        when(scores.findAll(null, null)).thenReturn(List.of());
        when(scores.findById(42L)).thenReturn(Optional.of(new Emp2()));
        if (api.method().equals(HttpMethod.POST) && api.path().equals("/api/dept/insert"))
            when(departments.findById(99)).thenReturn(Optional.empty());
        AbstractMockHttpServletRequestBuilder<?> builder = api.path().equals("/api/emp2/upload")
                ? multipart(api.path()).file(new MockMultipartFile("file", "test.csv", "text/csv", "NAME,POINT\nTEST,100".getBytes()))
                : request(api.method(), api.path());
        if (api.body() != null) builder.contentType("application/json").content(api.body());
        mvc.perform(builder.with(user(principal)).with(csrf())).andExpect(status().is(expected));
        if (expected == 403) verifyNoInteractions(departments, employees, scores);
    }

    @ParameterizedTest @MethodSource("apiCases")
    void eachApiChecksItsOwnPermissionAndRole(ApiCase api) throws Exception {
        boolean read = api.method().equals(HttpMethod.GET);
        assertApi(api, principal("DEVELOPER"), api.successStatus());
        assertApi(api, principal("USER"), read ? api.successStatus() : 403);
        assertApi(api, principal("USER", api.permission()), read ? api.successStatus() : 403);
        assertApi(api, principal("OPERATOR"), 403);
        for (String wrong : AccountPermissionSecurityTest.CODES) {
            if (!wrong.equals(api.permission())) assertApi(api, principal("OPERATOR", wrong), 403);
        }
        assertApi(api, principal("OTHER", api.permission()), 403);
        assertApi(api, principal("OPERATOR", api.permission()), api.successStatus());
        if (read) {
            var head = new ApiCase(HttpMethod.HEAD, api.path(), api.permission(), null, 200);
            assertApi(head, principal("DEVELOPER"), 200);
            assertApi(head, principal("USER"), 200);
            assertApi(head, principal("OPERATOR"), 403);
            assertApi(head, principal("OPERATOR", api.permission()), 200);
        }
    }
    @ParameterizedTest @MethodSource("apiCases")
    void restrictedUserNeedsExactReadAndCanNeverWriteEvenWithStoredWriteAuthority(ApiCase api) throws Exception {
        var denied=User.withUsername("restricted").password(TEST_HASH).authorities("ROLE_USER").build();
        assertApi(api,denied,403);
        var exact=User.withUsername("restricted").password(TEST_HASH).authorities("ROLE_USER",api.permission()).build();
        assertApi(api,exact,api.method().equals(HttpMethod.GET)?api.successStatus():403);
        var wrong=User.withUsername("restricted").password(TEST_HASH).authorities("ROLE_USER",api.permission().startsWith("EMP_")?"DEPT_READ":"EMP_READ").build();
        assertApi(api,wrong,403);
    }

    @Test void apiInventoryCoversEveryBusinessControllerEndpoint() {
        Set<Class<?>> controllers = Set.of(DeptRestController.class, EmpRestController.class, Emp2RestController.class);
        var actual = new HashSet<String>();
        context.getBean(RequestMappingHandlerMapping.class).getHandlerMethods().forEach((mapping, handler) -> {
            if (controllers.contains(handler.getBeanType())) {
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    for (var path : mapping.getPatternValues()) actual.add(method.name() + " " + path.replaceAll("\\{[^}]+}", "{id}"));
                }
            }
        });
        var expected = new HashSet<String>();
        apiCases().forEach(api -> expected.add(api.method().name() + " " + api.path().split("\\?")[0].replaceAll("/\\d+$", "/{id}")));
        assertThat(actual).hasSize(19).isEqualTo(expected);
    }

    @Test void authenticationAndCsrfApisRemainAvailableWithoutDomainPermissions() throws Exception {
        for (String role : new String[]{"DEVELOPER", "OPERATOR", "USER"}) {
            mvc.perform(get("/api/auth/me").with(user(principal(role))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.role").value(role))
                    .andExpect(jsonPath("$.permissions.length()").value(role.equals("USER") ? 3 : 0))
                    .andExpect(jsonPath("$.password").doesNotExist());
            mvc.perform(get("/api/csrf").with(user(principal(role)))).andExpect(status().isOk());
        }
        verifyNoInteractions(departments, employees, scores);
    }

    @Test void currentUserExposesOnlyGrantedBusinessPermissionsWithoutCredentialsOrFactors() throws Exception {
        mvc.perform(get("/api/auth/me").with(user(principal("OPERATOR",
                "EMP2_CREATE", "DEPT_READ", "DEPT_READ", "FACTOR_PASSWORD", "SCOPE_profile", "DEPT_OTHER", "EMP_CREATE_ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.username").value("role-test"))
                .andExpect(jsonPath("$.role").value("OPERATOR"))
                .andExpect(jsonPath("$.permissions.length()").value(2))
                .andExpect(jsonPath("$.permissions[0]").value("DEPT_READ"))
                .andExpect(jsonPath("$.permissions[1]").value("EMP2_CREATE"))
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.credentials").doesNotExist());
    }

    @Test void anonymousMissingCsrfAndUnmappedPathsCannotBypassChecks() throws Exception {
        mvc.perform(get("/api/dept/selectAll")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/emp/insert").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/dept/insert").with(user(principal("DEVELOPER")))).andExpect(status().isForbidden());
        mvc.perform(post("/api/dept/insert").with(user(principal("OPERATOR", "DEPT_CREATE")))).andExpect(status().isForbidden());
        mvc.perform(patch("/api/dept/update/99").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().isForbidden());
        for (String path : new String[]{"/api/dept/insert", "/api/dept/selectAll/extra", "/api/dept/insert/extra", "/api/unmapped"}) {
            mvc.perform(get(path).with(user(principal("OPERATOR", AccountPermissionSecurityTest.CODES.toArray(String[]::new)))))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/dept/selectAll").with(user(principal("OPERATOR", "DEPT_READ"))).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/emp2/statistics?permission=EMP2_READ").with(user(principal("OPERATOR"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(departments, employees, scores);
    }

    @Test void operatorAuthoritiesLoadedFromRepositoryAreUsedByApiChecks() throws Exception {
        var accounts = mock(jin.boot.erp.repository.AccountRepository.class);
        var permissions = mock(jin.boot.erp.repository.AccountPermissionRepository.class);
        var account = new Account();
        account.setId(7L); account.setUsername("operator"); account.setRole("OPERATOR");
        account.setPassword(TEST_HASH); account.setEnabled(true);
        when(accounts.findByUsername("operator")).thenReturn(Optional.of(account));
        when(permissions.findPermissionCodesByAccountId(7L)).thenReturn(AccountPermissionSecurityTest.CODES);
        var details = new CustomUserDetailsService(accounts, permissions).loadUserByUsername("operator");
        for (var api : apiCases().toList()) assertApi(api, details, api.successStatus());
    }
}
