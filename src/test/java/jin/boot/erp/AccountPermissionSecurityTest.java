package jin.boot.erp;

import jin.boot.erp.entity.Account;
import jin.boot.erp.entity.Permission;
import jin.boot.erp.entity.AccountPermission;
import jin.boot.erp.repository.AccountPermissionRepository;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.security.CustomUserDetailsService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccountPermissionSecurityTest {
    static final List<String> CODES = List.of(
            "DEPT_READ", "DEPT_CREATE", "DEPT_UPDATE", "DEPT_DELETE",
            "EMP_READ", "EMP_CREATE", "EMP_UPDATE", "EMP_DELETE",
            "EMP2_READ", "EMP2_CREATE", "EMP2_UPDATE", "EMP2_DELETE");
    AccountRepository accounts = mock(AccountRepository.class);
    AccountPermissionRepository permissions = mock(AccountPermissionRepository.class);
    CustomUserDetailsService users = new CustomUserDetailsService(accounts, permissions);

    Account account(long id, String username, String role) {
        var account = new Account();
        account.setId(id); account.setUsername(username); account.setRole(role); account.setEnabled(true);
        account.setPassword(new BCryptPasswordEncoder().encode(java.util.UUID.randomUUID().toString()));
        when(accounts.findByUsername(username)).thenReturn(Optional.of(account));
        return account;
    }

    @Test void operatorsReceiveOnlyTheirOwnAssignedAuthorities() {
        account(1L, "operator-a", "OPERATOR"); account(2L, "operator-b", "OPERATOR");
        when(permissions.findPermissionCodesByAccountId(1L)).thenReturn(List.of("DEPT_READ", "EMP2_UPDATE"));
        when(permissions.findPermissionCodesByAccountId(2L)).thenReturn(List.of("EMP_READ"));
        assertThat(users.loadUserByUsername("operator-a").getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_OPERATOR", "DEPT_READ", "EMP2_UPDATE");
        assertThat(users.loadUserByUsername("operator-b").getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_OPERATOR", "EMP_READ");
        verify(permissions).findPermissionCodesByAccountId(1L);
        verify(permissions).findPermissionCodesByAccountId(2L);
    }

    @Test void operatorWithoutGrantsKeepsOnlyRoleAndAllTwelveCodesMapToAuthorities() {
        account(3L, "operator", "OPERATOR");
        when(permissions.findPermissionCodesByAccountId(3L)).thenReturn(List.of());
        assertThat(users.loadUserByUsername("operator").getAuthorities()).extracting("authority")
                .containsExactly("ROLE_OPERATOR");
        when(permissions.findPermissionCodesByAccountId(3L)).thenReturn(CODES);
        var authorities = users.loadUserByUsername("operator").getAuthorities();
        assertThat(authorities).hasSize(13);
        assertThat(authorities).extracting("authority").contains(
                "DEPT_READ", "DEPT_CREATE", "DEPT_UPDATE", "DEPT_DELETE",
                "EMP_READ", "EMP_CREATE", "EMP_UPDATE", "EMP_DELETE",
                "EMP2_READ", "EMP2_CREATE", "EMP2_UPDATE", "EMP2_DELETE");
    }

    @Test void developerRequiresExplicitChatbotLookupWhileUserKeepsExistingReads() {
        for (String role : new String[]{"DEVELOPER", "USER"}) {
            var account = account(4L, role, role);
            account.setEnabled(false);
            var details = users.loadUserByUsername(role);
            assertThat(details.getAuthorities()).extracting("authority").containsExactlyInAnyOrderElementsOf(role.equals("USER") ? List.of("ROLE_USER","DEPT_READ","EMP_READ","EMP2_READ") : List.of("ROLE_DEVELOPER"));
            assertThat(details.isEnabled()).isFalse();
            assertThat(details.getPassword().equals(account.getPassword())).isTrue();
        }
        verify(permissions,times(1)).findPermissionCodesByAccountId(4L);
        verifyNoMoreInteractions(permissions);
    }
    @Test void developerOnlyLoadsExplicitChatbotGrantAndLookupFailureHasNoFallback() {
        account(7L,"dev","DEVELOPER");
        when(permissions.findPermissionCodesByAccountId(7L)).thenReturn(List.of("CHATBOT_USE","EMP_CREATE","ROLE_OPERATOR"));
        assertThat(users.loadUserByUsername("dev").getAuthorities()).extracting("authority").containsExactlyInAnyOrder("ROLE_DEVELOPER","CHATBOT_USE");
        when(permissions.findPermissionCodesByAccountId(7L)).thenThrow(new DataAccessResourceFailureException("fixture"));
        assertThatThrownBy(()->users.loadUserByUsername("dev")).isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test void permissionLookupFailureDoesNotSilentlyAuthenticateOperatorWithFallbackPermissions() {
        account(5L, "operator", "OPERATOR");
        when(permissions.findPermissionCodesByAccountId(5L)).thenThrow(new DataAccessResourceFailureException("mock unavailable table"));
        assertThatThrownBy(() -> users.loadUserByUsername("operator"))
                .isInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test void rememberMeReloadsOperatorPermissions() {
        account(6L, "operator", "OPERATOR");
        when(permissions.findPermissionCodesByAccountId(6L)).thenReturn(List.of("DEPT_READ"));
        var details = users.loadUserByUsername("operator");
        var services = new TokenBasedRememberMeServices(java.util.UUID.randomUUID().toString(), users);
        var loginRequest = new MockHttpServletRequest();
        loginRequest.addParameter("remember-me", "true");
        var loginResponse = new MockHttpServletResponse();
        services.loginSuccess(loginRequest, loginResponse,
                UsernamePasswordAuthenticationToken.authenticated(details, null, details.getAuthorities()));
        var cookie = loginResponse.getCookie("remember-me");
        assertThat(cookie != null).isTrue();
        var request = new MockHttpServletRequest(); request.setCookies(cookie);
        var authentication = services.autoLogin(request, new MockHttpServletResponse());
        assertThat(authentication.getAuthorities()).extracting("authority").contains("ROLE_OPERATOR", "DEPT_READ");
        when(permissions.findPermissionCodesByAccountId(6L)).thenReturn(List.of());
        var restored = services.autoLogin(request, new MockHttpServletResponse());
        assertThat(restored.getAuthorities()).extracting("authority").containsExactly("ROLE_OPERATOR");
    }

    @Test void accountPermissionReferencesMasterAndMasterCodeCannotInjectRole() {
        var operator = account(7L, "operator", "OPERATOR");
        var permission = new Permission("DEPT_READ", "부서 조회");
        var assignment = new AccountPermission(operator, permission);
        assertThat(assignment.getAccount()).isSameAs(operator);
        assertThat(assignment.getPermission()).isSameAs(permission);
        assertThat(assignment.getPermission().getPermissionCode()).isEqualTo("DEPT_READ");
        assertThat(permission.getPermissionName()).isEqualTo("부서 조회");
        when(permissions.findPermissionCodesByAccountId(7L)).thenReturn(List.of("DEPT_READ", "ROLE_DEVELOPER"));
        assertThat(users.loadUserByUsername("operator").getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_OPERATOR", "DEPT_READ");
    }
}
