package jin.boot.erp;

import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.*;
import jin.boot.erp.security.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 실제 Security/Controller/트랜잭션 Service + 독립 모의 저장소. Oracle 쓰기 없음. */
class RegistrationWorkflowTest {
    static final String VALID = "Aa1!" + UUID.randomUUID();
    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc @EnableWebSecurity @EnableTransactionManagement
    @Import({SecurityConfig.class, RegistrationController.class, RegistrationService.class, CurrentUserController.class, CsrfController.class, PermissionEvents.class, PermissionEventsController.class})
    static class Config {
        @Bean Store store(PasswordEncoder encoder) { return new Store(encoder); }
        @Bean AccountRepository accounts(Store s) {
            var repo = mock(AccountRepository.class);
            when(repo.findByUsername(anyString())).thenAnswer(c -> s.accounts.stream().filter(a -> a.getUsername().equals(c.getArgument(0))).findFirst());
            when(repo.findForPermissionUpdate(anyLong())).thenAnswer(c -> s.accounts.stream().filter(a -> a.getId().equals(c.getArgument(0))).findFirst());
            when(repo.findAllById(any())).thenAnswer(c -> s.accounts.stream().filter(a -> ((List<?>)c.getArgument(0)).contains(a.getId())).toList());
            when(repo.saveAndFlush(any(Account.class))).thenAnswer(c -> {
                Account a = c.getArgument(0);
                if (s.accounts.stream().anyMatch(row -> row.getUsername().equals(a.getUsername()))) throw new org.springframework.dao.DataIntegrityViolationException("mock unique username");
                a.setId((long)s.accounts.size()+1); s.accounts.add(a); return a;
            });
            return repo;
        }
        @Bean RegistrationPendingStore pending(Store s) {
            var pending = mock(RegistrationPendingStore.class);
            when(pending.pendingIds()).thenAnswer(c -> new ArrayList<>(s.waiting));
            when(pending.isPending(anyLong())).thenAnswer(c -> s.waiting.contains(c.getArgument(0)));
            doAnswer(c -> { s.waiting.add(c.getArgument(0)); return null; }).when(pending).markNew(anyLong());
            doAnswer(c -> {
                Long id = c.getArgument(0); s.accounts.stream().filter(a -> a.getId().equals(id)).findFirst().orElseThrow().setEnabled(true);
                s.waiting.remove(id); return null;
            }).when(pending).approve(anyLong());
            return pending;
        }
        @Bean AccountPermissionRepository assignments() {
            var repo = mock(AccountPermissionRepository.class);
            when(repo.findPermissionCodesByAccountId(2L)).thenReturn(List.of("DEPT_READ")); return repo;
        }
        @Bean UserDetailsService users(AccountRepository accounts, AccountPermissionRepository assignments) {
            return new CustomUserDetailsService(accounts, assignments);
        }
        @Bean PlatformTransactionManager transactionManager(Store s) { return new Transactions(s); }
    }
    static class Store {
        List<Account> accounts = new ArrayList<>(); Set<Long> waiting = new HashSet<>();
        Store(PasswordEncoder encoder) {
            for (String role : List.of("DEVELOPER", "OPERATOR", "USER")) {
                var a = new Account(); a.setId((long)accounts.size()+1); a.setUsername(role.toLowerCase()); a.setRole(role); a.setEnabled(!role.equals("USER"));
                a.setPassword(encoder.encode(VALID)); accounts.add(a);
            }
        }
    }
    static class Transactions extends AbstractPlatformTransactionManager {
        Store store; List<Account> before; Set<Long> waiting; int rollbacks;
        Transactions(Store store) { this.store = store; }
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object tx, TransactionDefinition definition) {
            before = store.accounts.stream().map(a -> { var copy = new Account(); copy.setId(a.getId()); copy.setUsername(a.getUsername()); copy.setRole(a.getRole()); copy.setEnabled(a.isEnabled()); copy.setPassword(a.getPassword()); return copy; }).toList();
            waiting = new HashSet<>(store.waiting);
        }
        protected void doCommit(DefaultTransactionStatus status) {}
        protected void doRollback(DefaultTransactionStatus status) {
            store.accounts = new ArrayList<>(before); store.waiting = waiting; rollbacks++;
        }
    }
    AnnotationConfigWebApplicationContext context; MockMvc mvc; Store store;
    @BeforeEach void setup() {
        context = new AnnotationConfigWebApplicationContext(); context.setServletContext(new MockServletContext());
        context.register(Config.class); context.refresh(); store = context.getBean(Store.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void close() { context.close(); }
    org.springframework.security.core.userdetails.UserDetails principal(String name) { return context.getBean(UserDetailsService.class).loadUserByUsername(name); }
    String payload(String name, String password, String confirm) {
        return new tools.jackson.databind.ObjectMapper().writeValueAsString(Map.of("username", name, "password", password, "confirmation", confirm));
    }
    org.springframework.test.web.servlet.ResultActions signup(String body) throws Exception {
        return mvc.perform(post("/api/auth/register").with(csrf()).contentType("application/json").content(body));
    }
    @Test void signupForcesDisabledUserStoresOnlyBcryptAndIgnoresPrivilegeInput() throws Exception {
        var body = payload("new-user", VALID, VALID).replaceFirst("}$", ",\"role\":\"DEVELOPER\",\"enabled\":true,\"permissions\":[\"EMP_READ\"]}");
        signup(body).andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.pending").value(true))
                .andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.confirmation").doesNotExist());
        var saved = store.accounts.getLast();
        assertThat(context.getBean(PasswordEncoder.class).matches(VALID, saved.getPassword())).isTrue();
        assertThat(saved.getPassword().startsWith("$2")).isTrue();
        assertThat(store.waiting).containsExactly(saved.getId());
        verifyNoInteractions(context.getBean(AccountPermissionRepository.class));
    }
    @Test void usernameCheckAndFinalRegistrationBothRejectDuplicates() throws Exception {
        mvc.perform(get("/api/auth/check-username?username=developer")).andExpect(status().isOk()).andExpect(jsonPath("$.available").value(false));
        mvc.perform(get("/api/auth/check-username?username=new-user")).andExpect(jsonPath("$.available").value(true));
        signup(payload("developer", VALID, VALID)).andExpect(status().isConflict());
        signup(payload("new-user", VALID, VALID)).andExpect(status().isCreated());
        signup(payload("new-user", VALID, VALID)).andExpect(status().isConflict());
        assertThat(store.accounts).hasSize(4);
    }
    @Test void databaseUniqueRaceIsConflictAndLeavesNoPendingOrPartialAccount() throws Exception {
        doThrow(new org.springframework.dao.DataIntegrityViolationException("mock concurrent duplicate"))
                .when(context.getBean(AccountRepository.class)).saveAndFlush(any());
        signup(payload("race-user", VALID, VALID)).andExpect(status().isConflict());
        assertThat(store.accounts).hasSize(3); assertThat(store.waiting).isEmpty();
        verify(context.getBean(RegistrationPendingStore.class), never()).markNew(anyLong());
    }
    static Stream<String> invalidPasswords() {
        return Stream.of("Aa1!short", "Aa1!" + "x".repeat(61), "aa1!" + "x".repeat(10), "AA1!" + "X".repeat(10),
                "Aa!!" + "x".repeat(10), "Aa12" + "x".repeat(10), VALID + " ", VALID + "\t", VALID + "\n", VALID + "\u00a0", VALID + "한", VALID + "😀");
    }
    @ParameterizedTest(name = "비밀번호 정책 위반 사례 {index}") @MethodSource("invalidPasswords")
    void serverRejectsPolicyViolationsWithoutSaving(String password) throws Exception {
        signup(payload("new-user", password, password)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.password").exists());
        verify(context.getBean(AccountRepository.class), never()).saveAndFlush(any());
    }
    @Test void usernameEqualityMismatchAndMalformedRequestsDoNotLeakCredentials() throws Exception {
        String equal = "Aa123456_9";
        signup(payload(equal, equal, equal)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.password").exists());
        signup(payload("new-user", VALID, VALID+"x")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.confirmation").exists());
        signup(payload("bad user", VALID, VALID)).andExpect(status().isBadRequest());
        signup("{bad").andExpect(status().isBadRequest());
        signup("{}").andExpect(status().isBadRequest());
        assertThat(new RegistrationController.RegisterRequest("user", VALID, VALID).toString().contains(VALID)).isFalse();
    }
    @Test void anonymousCsrfIsAvailableButRegistrationRequiresValidCsrfAndDoesNotOpenProtectedApis() throws Exception {
        mvc.perform(get("/api/csrf")).andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
        mvc.perform(post("/api/auth/register").contentType("application/json").content(payload("new-user", VALID, VALID))).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dept/selectAll")).andExpect(status().isUnauthorized());
    }
    @Test void approvalAllowsLoginOnlyAfterDeveloperActsAndPreservesExistingAccountsAndPermissions() throws Exception {
        signup(payload("new-user", VALID, VALID)).andExpect(status().isCreated());
        Long id = store.accounts.getLast().getId();
        mvc.perform(post("/login").with(csrf()).param("username", "new-user").param("password", VALID).param("remember-me", "true"))
                .andExpect(redirectedUrl("/login?error")).andExpect(cookie().maxAge("remember-me", 0));
        mvc.perform(get("/api/admin/accounts/pending").with(user(principal("developer")))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].username").value("new-user"));
        mvc.perform(post("/api/admin/accounts/"+id+"/approve").with(csrf()).with(user(principal("developer"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true)).andExpect(jsonPath("$.role").value("USER"));
        var login = mvc.perform(post("/login").with(csrf()).param("username", "new-user").param("password", VALID).param("remember-me", "true"))
                .andExpect(redirectedUrl("/")).andReturn();
        mvc.perform(get("/api/auth/me").cookie(login.getResponse().getCookie("remember-me"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("new-user")).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(get("/api/admin/accounts/pending").with(user(principal("developer")))).andExpect(jsonPath("$.length()").value(0));
        assertThat(store.accounts.getFirst().getRole()).isEqualTo("DEVELOPER"); assertThat(store.accounts.get(1).getRole()).isEqualTo("OPERATOR");
        assertThat(principal("operator").getAuthorities()).extracting("authority").containsExactlyInAnyOrder("ROLE_OPERATOR", "DEPT_READ");
        assertThat(store.accounts.get(2).isEnabled()).isFalse();
    }
    @Test void disabledRememberMeCookieCannotAuthenticateUntilApproval() throws Exception {
        signup(payload("new-user", VALID, VALID)); var details = principal("new-user");
        var services = new TokenBasedRememberMeServices(UUID.randomUUID().toString(), context.getBean(UserDetailsService.class));
        var login = new MockHttpServletRequest(); login.addParameter("remember-me", "true"); var response = new MockHttpServletResponse();
        services.loginSuccess(login, response, UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
        var request = new MockHttpServletRequest(); request.setCookies(response.getCookie("remember-me"));
        assertThat(services.autoLogin(request, new MockHttpServletResponse())).isNull();
        mvc.perform(post("/api/admin/accounts/4/approve").with(csrf()).with(user(principal("developer")))).andExpect(status().isOk());
        assertThat(services.autoLogin(request, new MockHttpServletResponse())).isNotNull();
    }
    @Test void operatorUserAndAnonymousCannotApproveOrReadPendingAndCsrfStillApplies() throws Exception {
        signup(payload("new-user", VALID, VALID));
        for (String role : List.of("OPERATOR", "USER")) {
            var details = org.springframework.security.core.userdetails.User.withUsername("test").password("unused").roles(role).build();
            if (role.equals("OPERATOR")) details = principal("operator");
            else { store.accounts.get(2).setEnabled(true); details=principal("user"); }
            mvc.perform(get("/api/admin/accounts/pending").with(user(details))).andExpect(status().isForbidden());
            mvc.perform(post("/api/admin/accounts/4/approve").with(csrf()).with(user(details))).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/admin/accounts/4/approve").with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/accounts/4/approve").with(user(principal("developer")))).andExpect(status().isForbidden());
        assertThat(store.accounts.getLast().isEnabled()).isFalse();
    }
    @Test void protectedRolesLegacyInactiveMissingAndDuplicateApprovalAreSafe() throws Exception {
        for (long id : List.of(1L,2L,3L,99L)) mvc.perform(post("/api/admin/accounts/"+id+"/approve").with(csrf()).with(user(principal("developer"))))
                .andExpect(status().is(id==99?404:id==3?409:403));
        signup(payload("new-user", VALID, VALID));
        for(int i=0;i<2;i++) mvc.perform(post("/api/admin/accounts/4/approve").with(csrf()).with(user(principal("developer")))).andExpect(status().isOk());
        verify(context.getBean(RegistrationPendingStore.class),times(1)).approve(4L);
    }
    @Test void pendingWriteFailureRollsBackNewAccountAndMissingMigrationSavesNothing() throws Exception {
        var pending = context.getBean(RegistrationPendingStore.class);
        doThrow(new org.springframework.dao.DataIntegrityViolationException("mock pending failure")).when(pending).markNew(anyLong());
        signup(payload("new-user", VALID, VALID)).andExpect(status().isConflict());
        assertThat(store.accounts).hasSize(3); assertThat(store.waiting).isEmpty();
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"회원가입·승인 DB 준비가 필요합니다."))
                .when(pending).requireReady();
        clearInvocations(context.getBean(AccountRepository.class));
        signup(payload("other-user", VALID, VALID)).andExpect(status().isServiceUnavailable());
        verify(context.getBean(AccountRepository.class), never()).saveAndFlush(any());
        assertThat(context.getBean(Transactions.class).rollbacks).isGreaterThanOrEqualTo(1);
    }
    @Test void minimumAndMaximumAsciiLengthsAreAccepted() throws Exception {
        for (int length : List.of(10,64)) {
            String password = "Aa1!" + "x".repeat(length-4);
            signup(payload("boundary-"+length, password, password)).andExpect(status().isCreated());
        }
    }
    @Test void approvalFailureRollsBackEnabledAndPendingTogether() throws Exception {
        signup(payload("new-user", VALID, VALID));
        doAnswer(c -> { store.accounts.getLast().setEnabled(true); store.waiting.remove(4L);
            throw new org.springframework.dao.DataIntegrityViolationException("mock approval failure"); })
                .when(context.getBean(RegistrationPendingStore.class)).approve(4L);
        mvc.perform(post("/api/admin/accounts/4/approve").with(csrf()).with(user(principal("developer")))).andExpect(status().isConflict());
        assertThat(store.accounts.getLast().isEnabled()).isFalse(); assertThat(store.waiting).contains(4L);
    }
    @Test void signupAndApprovalNotifyOnlyDevelopersAfterCommitAndNeverAfterRollback() throws Exception {
        var dev=mvc.perform(get("/api/auth/events").with(user(principal("developer")))).andReturn();
        var op=mvc.perform(get("/api/auth/events").with(user(principal("operator")))).andReturn();
        signup(payload("new-user",VALID,VALID)).andExpect(status().isCreated());
        awaitApprovalEvents(dev,1);
        assertThat(dev.getResponse().getContentAsString().contains("approval-pending-changed")).isTrue();
        assertThat(op.getResponse().getContentAsString().contains("approval-pending-changed")).isFalse();
        mvc.perform(get("/api/admin/accounts/pending").with(user(principal("developer")))).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post("/api/admin/accounts/4/approve").with(csrf()).with(user(principal("developer")))).andExpect(status().isOk());
        awaitApprovalEvents(dev,2);
        int count=dev.getResponse().getContentAsString().split("approval-pending-changed",-1).length-1;assertThat(count).isEqualTo(2);
        doThrow(new org.springframework.dao.DataIntegrityViolationException("mock signup failure")).when(context.getBean(RegistrationPendingStore.class)).markNew(anyLong());
        signup(payload("failed-user",VALID,VALID)).andExpect(status().isConflict());
        assertThat(dev.getResponse().getContentAsString().split("approval-pending-changed",-1).length-1).isEqualTo(count);
        context.getBean(PermissionEvents.class).closeUser("developer");context.getBean(PermissionEvents.class).closeUser("operator");
    }
    private static void awaitApprovalEvents(org.springframework.test.web.servlet.MvcResult result,int expected) throws Exception {
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while(result.getResponse().getContentAsString().split("approval-pending-changed",-1).length-1<expected
                &&System.nanoTime()<deadline)Thread.sleep(10);
        assertThat(result.getResponse().getContentAsString().split("approval-pending-changed",-1).length-1).isEqualTo(expected);
    }
}
