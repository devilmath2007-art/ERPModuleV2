package jin.boot.erp;

import jin.boot.erp.entity.*;
import jin.boot.erp.repository.*;
import jin.boot.erp.security.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 실제 Security 필터/Controller/트랜잭션 Service, 모의 저장소. Oracle 쓰기 없음. */
class PermissionAdminTest {
    static final String PASSWORD = UUID.randomUUID().toString();
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc @EnableWebSecurity @EnableTransactionManagement
    @Import({SecurityConfig.class, CurrentUserController.class, AccountPermissionAdminController.class,
            AccountPermissionAdminService.class, PermissionEvents.class, PermissionEventsController.class, UserAccountAdminController.class, UserAccountAdminService.class, ReadConfig.class})
    static class Config {
        @Bean Store store() { return new Store(); }
        @Bean AccountRepository accounts(Store s, PasswordEncoder encoder) {
            s.accounts.forEach(a -> a.setPassword(encoder.encode(PASSWORD)));
            var repo = mock(AccountRepository.class);
            when(repo.findByUsername(anyString())).thenAnswer(c -> s.accounts.stream().filter(a -> a.getUsername().equals(c.getArgument(0))).findFirst());
            when(repo.findById(anyLong())).thenAnswer(c -> s.accounts.stream().filter(a -> a.getId().equals(c.getArgument(0))).findFirst());
            when(repo.findForPermissionUpdate(anyLong())).thenAnswer(c -> repo.findById(c.getArgument(0)));
            when(repo.findAll(any(Sort.class))).thenAnswer(c -> List.copyOf(s.accounts));
            return repo;
        }
        @Bean PermissionRepository master(Store s) {
            var repo = mock(PermissionRepository.class);
            when(repo.findAll(any(Sort.class))).thenAnswer(c -> s.catalog);
            when(repo.findAll()).thenAnswer(c -> s.catalog);
            when(repo.findAllById(any())).thenAnswer(c -> s.catalog.stream().filter(p -> ((List<?>)c.getArgument(0)).contains(p.getPermissionId())).toList());
            return repo;
        }
        @Bean AccountPermissionRepository assignments(Store s) {
            var repo = mock(AccountPermissionRepository.class);
            when(repo.findAssignments(anyLong())).thenAnswer(c -> s.rows.stream().filter(ap -> ap.getAccount().getId().equals(c.getArgument(0))).toList());
            when(repo.findPermissionCodesByAccountId(anyLong())).thenAnswer(c -> repo.findAssignments(c.getArgument(0)).stream().map(ap -> ap.getPermission().getPermissionCode()).toList());
            when(repo.countByAccount()).thenReturn(List.of());
            doAnswer(c -> { ((Iterable<?>)c.getArgument(0)).forEach(s.rows::remove); return null; }).when(repo).deleteAll(any(Iterable.class));
            when(repo.saveAll(any())).thenAnswer(c -> {
                var added = new ArrayList<AccountPermission>();
                ((Iterable<AccountPermission>)c.getArgument(0)).forEach(ap -> { s.rows.add(ap); added.add(ap); }); return added;
            });
            return repo;
        }
        @Bean UserReadPolicyStore readPolicy(Store s) {
            var policy=mock(UserReadPolicyStore.class);
            when(policy.isManaged(anyLong())).thenAnswer(c->s.managed.contains(c.getArgument(0)));
            doAnswer(c->{s.managed.add(c.getArgument(0));return null;}).when(policy).manage(anyLong());
            doAnswer(c->{s.accounts.stream().filter(a->a.getId().equals(c.getArgument(0))).findFirst().orElseThrow().setRole("OPERATOR");return null;}).when(policy).promote(anyLong());
            doAnswer(c->{Long id=c.getArgument(0);s.accounts.stream().filter(a->a.getId().equals(id)).findFirst().orElseThrow().setRole("USER");s.managed.add(id);return null;}).when(policy).demote(anyLong());
            return policy;
        }
        @Bean UserDetailsService users(AccountRepository accounts, AccountPermissionRepository assignments, UserReadPolicyStore readPolicy) {
            return new CustomUserDetailsService(accounts, assignments, readPolicy);
        }
        @Bean PlatformTransactionManager transactionManager(Store s) { return new Transactions(s); }
    }
    static class Store {
        List<Account> accounts = new ArrayList<>();
        List<Permission> catalog = new ArrayList<>();
        List<AccountPermission> rows = new ArrayList<>();
        Set<Long> managed=new HashSet<>();
        Store() {
            for (String role : List.of("DEVELOPER", "OPERATOR", "USER")) {
                var a = new Account(); a.setId((long)accounts.size()+1); a.setUsername(role.toLowerCase()); a.setRole(role); a.setEnabled(true); accounts.add(a);
            }
            long id = 201;
            for (String code : AccountPermissionSecurityTest.CODES) {
                var permission = new Permission(code, code + " name"); ReflectionTestUtils.setField(permission, "permissionId", id++); catalog.add(permission);
            }
            rows.add(new AccountPermission(accounts.get(1), catalog.getFirst()));
        }
    }
    static class Transactions extends AbstractPlatformTransactionManager {
        final Store store; List<AccountPermission> snapshot; Set<Long> managed; Map<Long,String> roles; int commits, rollbacks;
        Transactions(Store store) { this.store = store; }
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object tx, TransactionDefinition definition) {
            snapshot = new ArrayList<>(store.rows);managed=new HashSet<>(store.managed);
            roles=store.accounts.stream().collect(java.util.stream.Collectors.toMap(Account::getId,Account::getRole));
        }
        protected void doCommit(DefaultTransactionStatus status) { commits++; }
        protected void doRollback(DefaultTransactionStatus status) {
            store.rows.clear();store.rows.addAll(snapshot);store.managed.clear();store.managed.addAll(managed);
            store.accounts.forEach(a->a.setRole(roles.get(a.getId())));rollbacks++;
        }
    }
    AnnotationConfigWebApplicationContext context;
    MockMvc mvc; Store store;
    @BeforeEach void setup() {
        context = new AnnotationConfigWebApplicationContext(); context.setServletContext(new MockServletContext());
        context.register(Config.class); context.refresh(); store = context.getBean(Store.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void close() { context.close(); }
    org.springframework.security.core.userdetails.UserDetails principal(String role) {
        return context.getBean(UserDetailsService.class).loadUserByUsername(role.toLowerCase());
    }
    String ids(String... codes) {
        return "{\"permissionIds\":" + store.catalog.stream().filter(p -> List.of(codes).contains(p.getPermissionCode())).map(Permission::getPermissionId).toList() + "}";
    }
    ResultActions save(String body) throws Exception {
        return mvc.perform(put("/api/admin/accounts/2/permissions").with(user(principal("DEVELOPER"))).with(csrf()).contentType("application/json").content(body));
    }
    @Test void developerReadsSafeAccountCatalogAndGrants() throws Exception {
        mvc.perform(get("/api/admin/accounts").with(user(principal("DEVELOPER")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3)).andExpect(jsonPath("$[0].username").value("developer"))
                .andExpect(jsonPath("$[0].enabled").value(true)).andExpect(jsonPath("$[0].password").doesNotExist());
        mvc.perform(get("/api/admin/permissions").with(user(principal("DEVELOPER")))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(12));
        mvc.perform(get("/api/admin/accounts/2/permissions").with(user(principal("DEVELOPER")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions[0].code").value("DEPT_READ"));
    }
    @Test void operatorUserAndAnonymousCannotUseAnyAdminEndpoint() throws Exception {
        for (String role : List.of("OPERATOR", "USER")) {
            for (String path : List.of("/api/admin/accounts", "/api/admin/permissions", "/api/admin/accounts/2/permissions"))
                mvc.perform(get(path).with(user(principal(role)))).andExpect(status().isForbidden());
            mvc.perform(put("/api/admin/accounts/2/permissions").with(user(principal(role))).with(csrf()).contentType("application/json").content(ids())).andExpect(status().isForbidden());
            mvc.perform(get("/AccountPermissionsView").with(user(principal(role)))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/admin/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/admin/accounts/2/permissions").with(csrf()).contentType("application/json").content(ids())).andExpect(status().isUnauthorized());
        assertThat(store.rows).hasSize(1);
    }
    @Test void protectedTargetsAndMissingAccountsAreRejected() throws Exception {
        for (long id : List.of(1L, 3L, 99L)) mvc.perform(put("/api/admin/accounts/"+id+"/permissions")
                .with(user(principal("DEVELOPER"))).with(csrf()).contentType("application/json").content(ids()))
                .andExpect(status().is(id == 99 ? 404 : 403));
        mvc.perform(get("/api/admin/accounts/99/permissions").with(user(principal("DEVELOPER")))).andExpect(status().isNotFound());
        assertThat(store.rows).hasSize(1);
        assertThat(store.accounts).allMatch(Account::isEnabled);
        assertThat(store.accounts.getFirst().getRole()).isEqualTo("DEVELOPER");
    }
    @Test void invalidDuplicateAndUnknownIdsAndMissingCsrfAreRejected() throws Exception {
        for (String body : List.of("{}", "{\"permissionIds\":[201,201]}", "{\"permissionIds\":[99999]}", "{\"permissionIds\":[null]}", "{\"permissionIds\":[-1]}", "{\"permissionIds\":\"invalid\"}", "{bad"))
            save(body).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/accounts/2/permissions").with(user(principal("DEVELOPER"))).contentType("application/json").content(ids())).andExpect(status().isForbidden());
        assertThat(store.rows).hasSize(1);
    }
    @Test void sameLoggedInSessionSeesGrantAndRevokeWithoutRelogin() throws Exception {
        var login = mvc.perform(post("/login").with(csrf()).param("username", "operator").param("password", PASSWORD)).andExpect(status().isFound()).andReturn();
        var session = (MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        save(ids("DEPT_READ", "EMP_READ")).andExpect(status().isOk());
        // 허용된 업무 API는 아래 테스트 전용 Controller에서 200 반환한다.
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.permissions").value(org.hamcrest.Matchers.hasItem("EMP_READ")));
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isOk());
        assertThat(session).isNotNull();
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
        save(ids("DEPT_READ")).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dept/selectAll").session(session)).andExpect(status().isOk());
        assertThat(session.isInvalid()).isFalse();
    }
    @Test void rememberMeSessionAlsoRechecksEveryRequest() throws Exception {
        var result = mvc.perform(post("/login").with(csrf()).param("username", "operator").param("password", PASSWORD)
                .param("remember-me", "on")).andExpect(status().isFound()).andReturn();
        var cookie = result.getResponse().getCookie("remember-me"); assertThat(cookie).isNotNull();
        save(ids("DEPT_READ", "EMP_READ")).andExpect(status().isOk());
        var restored = mvc.perform(get("/api/emp/selectAll").cookie(cookie).session(new MockHttpSession())).andExpect(status().isOk()).andReturn();
        var session = (MockHttpSession)restored.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
        save(ids("DEPT_READ")).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/emp/selectAll").cookie(cookie)).andExpect(status().isForbidden());
        save(ids("DEPT_READ", "EMP_READ")).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isOk());
    }
    @Test void rollbackRestoresAllAssignmentsAndEmitsNoChange() throws Exception {
        var stream = mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andExpect(request().asyncStarted()).andReturn();
        doThrow(new org.springframework.dao.DataIntegrityViolationException("mock failure")).when(context.getBean(AccountPermissionRepository.class)).flush();
        save(ids("EMP_READ")).andExpect(status().isConflict());
        assertThat(context.getBean(Transactions.class).rollbacks).isEqualTo(1);
        assertThat(store.rows).extracting(ap -> ap.getPermission().getPermissionCode()).containsExactly("DEPT_READ");
        assertThat(stream.getResponse().getContentAsString()).doesNotContain("permissions-changed");
    }
    @Test void committedNotificationIsOnlyDeliveredToTargetUser() throws Exception {
        var target = mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andExpect(request().asyncStarted()).andReturn();
        var secondSession = mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andExpect(request().asyncStarted()).andReturn();
        var other = mvc.perform(get("/api/auth/events").with(user(principal("DEVELOPER")))).andExpect(request().asyncStarted()).andReturn();
        save(ids("DEPT_READ", "EMP_READ")).andExpect(status().isOk());
        assertThat(target.getResponse().getContentAsString()).contains("permissions-changed").doesNotContain("operator", "EMP_READ");
        assertThat(secondSession.getResponse().getContentAsString()).contains("permissions-changed");
        assertThat(other.getResponse().getContentAsString()).doesNotContain("permissions-changed");
    }
    @Test void completedSseConnectionReleasesUserSubscription() throws Exception {
        var request = mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andExpect(request().asyncStarted()).andReturn();
        var events = context.getBean(PermissionEvents.class);
        events.closeUser("operator");
        mvc.perform(asyncDispatch(request)).andExpect(status().isOk());
        assertThat(events.connectionCount()).isZero();
    }
    @Test void emptySelectionRevokesAllAndRolesRetainTheirPolicy() throws Exception {
        save(ids()).andExpect(status().isOk()).andExpect(jsonPath("$.permissions").isEmpty());
        for (String role : List.of("DEVELOPER", "USER")) mvc.perform(get("/api/emp/selectAll").with(user(principal(role)))).andExpect(status().isOk());
        mvc.perform(get("/api/dept/selectAll").with(user(principal("OPERATOR")))).andExpect(status().isForbidden());
    }
    @Test void unavailablePermissionStoreNeverFallsBackToSessionAuthorities() throws Exception {
        var stale = principal("OPERATOR");
        when(context.getBean(AccountPermissionRepository.class).findPermissionCodesByAccountId(2L))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("mock unavailable"));
        mvc.perform(get("/api/dept/selectAll").with(user(stale))).andExpect(status().isServiceUnavailable());
    }
    @Test void disabledOperatorCannotContinueUsingItsSession() throws Exception {
        var stale = principal("OPERATOR"); store.accounts.get(1).setEnabled(false);
        mvc.perform(get("/api/dept/selectAll").with(user(stale))).andExpect(status().isUnauthorized());
    }
    @Test void sameUserSessionLosesIndividualAndAllReadsWithoutDefaultRoleBypass() throws Exception {
        var login=mvc.perform(post("/login").with(csrf()).param("username","user").param("password",PASSWORD)).andExpect(status().isFound()).andReturn();
        var session=(MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isOk());
        mvc.perform(put("/api/admin/accounts/3/read-permissions").with(user(principal("DEVELOPER"))).with(csrf())
                .contentType("application/json").content(ids("DEPT_READ"))).andExpect(status().isOk());
        mvc.perform(get("/api/dept/selectAll").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/accounts/3/read-permissions").with(user(principal("DEVELOPER"))).with(csrf())
                .contentType("application/json").content(ids())).andExpect(status().isOk());
        mvc.perform(get("/api/dept/selectAll").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.permissions").isEmpty());
    }
    @Test void promotionPreservesOnlyEffectiveReadsAndRefreshesSameRememberMeSession() throws Exception {
        store.managed.add(3L);
        store.rows.add(new AccountPermission(store.accounts.get(2),store.catalog.stream().filter(p->p.getPermissionCode().equals("DEPT_READ")).findFirst().orElseThrow()));
        store.rows.add(new AccountPermission(store.accounts.get(2),store.catalog.stream().filter(p->p.getPermissionCode().equals("EMP_CREATE")).findFirst().orElseThrow()));
        var login=mvc.perform(post("/login").with(csrf()).param("username","user").param("password",PASSWORD).param("remember-me","true")).andReturn();
        var cookie=login.getResponse().getCookie("remember-me");
        var remembered=mvc.perform(get("/api/auth/me").cookie(cookie).session(new MockHttpSession())).andExpect(status().isOk()).andReturn();
        var session=(MockHttpSession)remembered.getRequest().getSession(false);
        mvc.perform(post("/api/admin/accounts/3/promote").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.role").value("OPERATOR"))
                .andExpect(jsonPath("$.permissions.length()").value(1)).andExpect(jsonPath("$.permissions[0]").value("DEPT_READ"));
        mvc.perform(get("/api/dept/selectAll").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/api/emp/insert").session(session).with(csrf()).contentType("application/json").content("{}" )).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(jsonPath("$.role").value("OPERATOR"));
    }
    @Test void unmanagedPromotionMaterializesAllThreeReadsWithoutWrites() throws Exception {
        mvc.perform(post("/api/admin/accounts/3/promote").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.permissions.length()").value(3));
        assertThat(store.rows.stream().filter(a->a.getAccount().getId().equals(3L)).map(a->a.getPermission().getPermissionCode()).toList())
                .containsExactlyInAnyOrder("DEPT_READ","EMP_READ","EMP2_READ");
        // 승급 이후 기존 12개 Permission API를 그대로 사용할 수 있다.
        mvc.perform(put("/api/admin/accounts/3/permissions").with(user(principal("DEVELOPER"))).with(csrf())
                .contentType("application/json").content(ids("DEPT_READ","EMP_CREATE"))).andExpect(status().isOk());
    }
    @Test void userManagementIsDeveloperOnlyAndRejectsWritesProtectedTargetsAndInvalidIds() throws Exception {
        for(String role:List.of("USER","OPERATOR")) {
            mvc.perform(get("/api/admin/accounts/3/read-permissions").with(user(principal(role)))).andExpect(status().isForbidden());
            mvc.perform(post("/api/admin/accounts/3/promote").with(user(principal(role))).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/admin/accounts/3/read-permissions")).andExpect(status().isUnauthorized());
        for(String body:List.of(ids("EMP_CREATE"),"{\"permissionIds\":[201,201]}","{\"permissionIds\":[99999]}","{}"))
            mvc.perform(put("/api/admin/accounts/3/read-permissions").with(user(principal("DEVELOPER"))).with(csrf()).contentType("application/json").content(body)).andExpect(status().isBadRequest());
        for(long id:List.of(1L,2L,99L)) mvc.perform(post("/api/admin/accounts/"+id+"/promote").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().is(id==99?404:403));
        store.accounts.get(2).setEnabled(false);
        mvc.perform(post("/api/admin/accounts/3/promote").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().isConflict());
        assertThat(store.managed).isEmpty();
    }
    @Test void readPolicyStorageFailureRollsBackAssignmentsAndPromotionDoesNotRun() throws Exception {
        doThrow(new org.springframework.dao.DataIntegrityViolationException("mock read policy failure")).when(context.getBean(UserReadPolicyStore.class)).manage(3L);
        mvc.perform(put("/api/admin/accounts/3/read-permissions").with(user(principal("DEVELOPER"))).with(csrf()).contentType("application/json").content(ids("DEPT_READ"))).andExpect(status().isConflict());
        assertThat(store.rows).hasSize(1);assertThat(store.accounts.get(2).getRole()).isEqualTo("USER");
        verify(context.getBean(UserReadPolicyStore.class),never()).promote(anyLong());
    }
    ResultActions demote(long id) throws Exception {
        return mvc.perform(post("/api/admin/accounts/"+id+"/demote").with(user(principal("DEVELOPER"))).with(csrf()));
    }
    List<String> codes(long id) {
        return store.rows.stream().filter(a->a.getAccount().getId().equals(id)).map(a->a.getPermission().getPermissionCode()).toList();
    }
    void denyAllWrites(MockHttpSession session) throws Exception {
        for(String domain:List.of("dept","emp","emp2")) {
            mvc.perform(post("/api/"+domain+"/insert").session(session).with(csrf()).contentType("application/json").content("{}" )).andExpect(status().isForbidden());
            mvc.perform(put("/api/"+domain+"/update/99").session(session).with(csrf()).contentType("application/json").content("{}" )).andExpect(status().isForbidden());
            mvc.perform(delete("/api/"+domain+"/delete/99").session(session).with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(multipart("/api/emp2/upload").file(new MockMultipartFile("file","test.csv","text/csv","NAME,POINT\nTEST,100".getBytes()))
                .session(session).with(csrf())).andExpect(status().isForbidden());
    }
    @Test void demotionKeepsExactReadRowsAndRemovesEveryWriteWithoutChangingAccountCredentialsOrEnabled() throws Exception {
        save(ids(AccountPermissionSecurityTest.CODES.toArray(String[]::new))).andExpect(status().isOk());
        var reads=store.rows.stream().filter(a->a.getAccount().getId().equals(2L)&&a.getPermission().getPermissionCode().endsWith("_READ")).toList();
        String hash=store.accounts.get(1).getPassword();boolean enabled=store.accounts.get(1).isEnabled();
        demote(2).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER")).andExpect(jsonPath("$.managed").value(true))
                .andExpect(jsonPath("$.permissions.length()").value(3));
        assertThat(codes(2)).containsExactlyInAnyOrder("DEPT_READ","EMP_READ","EMP2_READ");
        assertThat(store.rows).containsAll(reads);assertThat(store.managed).contains(2L);
        assertThat(store.accounts.get(1).getPassword().equals(hash)).isTrue();assertThat(store.accounts.get(1).isEnabled()).isEqualTo(enabled);
        verify(context.getBean(AccountRepository.class),never()).save(any());
    }
    @Test void userOperatorUserRoundTripKeepsSameSessionAndExactReadsAndBlocksWritesIncludingCsv() throws Exception {
        mvc.perform(put("/api/admin/accounts/3/read-permissions").with(user(principal("DEVELOPER"))).with(csrf())
                .contentType("application/json").content(ids("DEPT_READ","EMP2_READ"))).andExpect(status().isOk());
        var login=mvc.perform(post("/login").with(csrf()).param("username","user").param("password",PASSWORD)).andExpect(status().isFound()).andReturn();
        var session=(MockHttpSession)login.getRequest().getSession(false);
        mvc.perform(post("/api/admin/accounts/3/promote").with(user(principal("DEVELOPER"))).with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/admin/accounts/3/permissions").with(user(principal("DEVELOPER"))).with(csrf())
                .contentType("application/json").content(ids("DEPT_READ","EMP2_READ","EMP_CREATE","EMP2_CREATE","EMP2_UPDATE","EMP2_DELETE"))).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.role").value("OPERATOR"));
        demote(3).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.role").value("USER")).andExpect(jsonPath("$.permissions.length()").value(2));
        mvc.perform(get("/api/dept/selectAll").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/emp2/selectAll").session(session)).andExpect(status().isOk());
        mvc.perform(get("/api/emp/selectAll").session(session)).andExpect(status().isForbidden());
        denyAllWrites(session);assertThat(session.isInvalid()).isFalse();
    }
    @Test void demotionWithZeroReadsCannotFallBackToDefaultUserReadAccess() throws Exception {
        save(ids("EMP_CREATE","EMP2_CREATE")).andExpect(status().isOk());
        var stale=principal("OPERATOR");assertThat(store.managed).doesNotContain(2L);
        demote(2).andExpect(status().isOk()).andExpect(jsonPath("$.permissions").isEmpty());
        for(String domain:List.of("dept","emp","emp2")) mvc.perform(get("/api/"+domain+"/selectAll").with(user(stale))).andExpect(status().isForbidden());
        assertThat(codes(2)).isEmpty();assertThat(store.managed).contains(2L);
    }
    @Test void rememberMeSessionAndOriginalCookieCannotRestoreOperatorWritesAfterDemotion() throws Exception {
        save(ids("DEPT_READ","EMP_READ","EMP2_CREATE")).andExpect(status().isOk());
        var login=mvc.perform(post("/login").with(csrf()).param("username","operator").param("password",PASSWORD).param("remember-me","true")).andReturn();
        var cookie=login.getResponse().getCookie("remember-me");assertThat(cookie).isNotNull();
        var before=mvc.perform(get("/api/auth/me").cookie(cookie).session(new MockHttpSession())).andExpect(jsonPath("$.role").value("OPERATOR")).andReturn();
        var session=(MockHttpSession)before.getRequest().getSession(false);
        demote(2).andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(jsonPath("$.role").value("USER")).andExpect(jsonPath("$.permissions.length()").value(2));
        denyAllWrites(session);
        mvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(post("/api/emp2/upload").cookie(cookie).with(csrf())).andExpect(status().isForbidden());
    }
    @Test void demotionSendsAfterCommitToAllTargetDevicesOnlyAndKeepsTheirConnections() throws Exception {
        var first=mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andReturn();
        var second=mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andReturn();
        var other=mvc.perform(get("/api/auth/events").with(user(principal("DEVELOPER")))).andReturn();
        demote(2).andExpect(status().isOk());
        assertThat(first.getResponse().getContentAsString().contains("permissions-changed")).isTrue();
        assertThat(second.getResponse().getContentAsString().contains("permissions-changed")).isTrue();
        assertThat(other.getResponse().getContentAsString().contains("permissions-changed")).isFalse();
        assertThat(context.getBean(PermissionEvents.class).connectionCount()).isEqualTo(3);
    }
    @Test void demotionIsDeveloperOnlyCsrfProtectedAndRejectsDeveloperUserAndMissingTargets() throws Exception {
        for(String role:List.of("OPERATOR","USER")) mvc.perform(post("/api/admin/accounts/2/demote").with(user(principal(role))).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/accounts/2/demote").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/accounts/2/demote").with(user(principal("DEVELOPER")))).andExpect(status().isForbidden());
        demote(1).andExpect(status().isForbidden());demote(3).andExpect(status().isForbidden());demote(99).andExpect(status().isNotFound());
        assertThat(store.accounts.getFirst().getRole()).isEqualTo("DEVELOPER");assertThat(store.accounts.get(1).getRole()).isEqualTo("OPERATOR");
        assertThat(store.managed).isEmpty();
    }
    @Test void schemaPreparationIsRequiredBeforeDemotionMutatesAnyPermission() throws Exception {
        save(ids("DEPT_READ","EMP2_CREATE")).andExpect(status().isOk());
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"SQL 준비가 필요합니다."))
                .when(context.getBean(UserReadPolicyStore.class)).requireReady();
        demote(2).andExpect(status().isServiceUnavailable());
        assertThat(codes(2)).containsExactlyInAnyOrder("DEPT_READ","EMP2_CREATE");assertThat(store.accounts.get(1).getRole()).isEqualTo("OPERATOR");
        verify(context.getBean(UserReadPolicyStore.class),never()).demote(anyLong());
    }
    @Test void failedDemotionRollsBackRoleFlagAndWritesAndDoesNotNotifyDevices() throws Exception {
        save(ids("DEPT_READ","EMP2_CREATE")).andExpect(status().isOk());
        var stream=mvc.perform(get("/api/auth/events").with(user(principal("OPERATOR")))).andReturn();
        doAnswer(c->{store.accounts.get(1).setRole("USER");store.managed.add(2L);throw new org.springframework.dao.DataIntegrityViolationException("mock demotion failure");})
                .when(context.getBean(UserReadPolicyStore.class)).demote(2L);
        demote(2).andExpect(status().isConflict());
        assertThat(codes(2)).containsExactlyInAnyOrder("DEPT_READ","EMP2_CREATE");assertThat(store.accounts.get(1).getRole()).isEqualTo("OPERATOR");
        assertThat(store.managed).doesNotContain(2L);assertThat(stream.getResponse().getContentAsString().contains("permissions-changed")).isFalse();
    }
    @Test void disabledOperatorRemainsDisabledAndDemotionCannotRunTwice() throws Exception {
        store.accounts.get(1).setEnabled(false);demote(2).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(false));
        demote(2).andExpect(status().isForbidden());assertThat(store.accounts.get(1).isEnabled()).isFalse();
        verify(context.getBean(UserReadPolicyStore.class),times(1)).demote(2L);
    }
    private AccountPermission chatbotRow(long accountId) {
        var permission=new Permission("CHATBOT_USE","챗봇 사용");ReflectionTestUtils.setField(permission,"permissionId",999L);store.catalog.add(permission);
        var row=new AccountPermission(store.accounts.stream().filter(a->a.getId()==accountId).findFirst().orElseThrow(),permission);
        ReflectionTestUtils.setField(row,"id",900L);store.rows.add(row);return row;
    }
    @Test void legacyReplacePreservesChatbotAndOmitsItFromLegacyEditableResult() throws Exception {
        chatbotRow(2);save(ids()).andExpect(status().isOk()).andExpect(jsonPath("$.permissions.length()").value(0));
        assertThat(codes(2)).containsExactly("CHATBOT_USE");
    }
    @Test void demotionAuditsChatbotRemovalAndPromotionNeverRestoresIt() {
        chatbotRow(2);var service=context.getBean(UserAccountAdminService.class);
        var audit=mock(ChatbotPermissionAudit.class);var policy=mock(ChatbotUsePolicy.class);
        when(policy.manager()).thenReturn(new ChatbotUsePolicy.Access(1,"developer","DEVELOPER",999L,null,false,"fixture"));
        ReflectionTestUtils.setField(service,"chatbotAudit",audit);ReflectionTestUtils.setField(service,"chatbotPolicy",policy);
        service.demote(2L);assertThat(codes(2)).doesNotContain("CHATBOT_USE");
        verify(audit).append(eq(1L),eq(2L),eq(false),eq(900L),isNull(),anyString(),anyString());
        service.promote(2L);assertThat(codes(2)).doesNotContain("CHATBOT_USE");
    }
    @Test void demotionChatbotAuditFailureRollsBackRoleAndAssignment() {
        var row=chatbotRow(2);var service=context.getBean(UserAccountAdminService.class);
        var audit=mock(ChatbotPermissionAudit.class);var policy=mock(ChatbotUsePolicy.class);
        when(policy.manager()).thenReturn(new ChatbotUsePolicy.Access(1,"developer","DEVELOPER",999L,null,false,"fixture"));
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("mock audit")).when(audit).append(anyLong(),anyLong(),anyBoolean(),any(),any(),anyString(),anyString());
        ReflectionTestUtils.setField(service,"chatbotAudit",audit);ReflectionTestUtils.setField(service,"chatbotPolicy",policy);
        assertThatThrownBy(()->service.demote(2L)).isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(store.rows).contains(row);assertThat(store.accounts.get(1).getRole()).isEqualTo("OPERATOR");
    }
    @Configuration(proxyBeanMethods = false)
    static class ReadConfig {
        @Bean ReadEndpoints readEndpoints() { return new ReadEndpoints(); }
    }
    @org.springframework.web.bind.annotation.RestController
    static class ReadEndpoints {
        @org.springframework.web.bind.annotation.GetMapping({"/api/dept/selectAll", "/api/emp/selectAll", "/api/emp2/selectAll"})
        List<String> read() { return List.of(); }
    }
}
