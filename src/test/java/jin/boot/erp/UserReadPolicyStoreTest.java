package jin.boot.erp;

import jin.boot.erp.security.UserReadPolicyStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.*;

class UserReadPolicyStoreTest {
    @Test void migrationFallbackOnlyAppliesBeforeAnAccountHasExplicitReadPolicy() {
        var jdbc=mock(JdbcTemplate.class);var policy=new UserReadPolicyStore(jdbc);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(0);
        assertThat(policy.isManaged(3L)).isFalse();
        assertThatThrownBy(policy::requireReady).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(1);
        when(jdbc.queryForObject(anyString(),eq(Integer.class),eq(3L))).thenReturn(1);
        assertThat(policy.isManaged(3L)).isTrue();
        when(jdbc.update(anyString(),eq(3L))).thenReturn(1);policy.manage(3L);policy.promote(3L);
        var sql=org.mockito.ArgumentCaptor.forClass(String.class);verify(jdbc,times(2)).update(sql.capture(),eq(3L));
        assertThat(sql.getAllValues().get(0)).contains("SET READ_POLICY_MANAGED = 1");
        assertThat(sql.getAllValues().get(1)).contains("SET ROLE = 'OPERATOR'", "ROLE = 'USER'", "ENABLED = 1");
        assertThat(sql.getAllValues()).noneMatch(s->s.contains("PASSWORD"));
    }
    @Test void unavailableStorageMustNotSilentlyRestoreDefaultReads() {
        var jdbc=mock(JdbcTemplate.class);var policy=new UserReadPolicyStore(jdbc);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("mock unavailable"));
        assertThatThrownBy(()->policy.isManaged(3L)).isInstanceOf(org.springframework.dao.DataAccessException.class);
    }
    @Test void demotionAtomicallySetsManagedUserWithoutChangingEnabledOrPassword() {
        var jdbc=mock(JdbcTemplate.class);var policy=new UserReadPolicyStore(jdbc);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(1);
        when(jdbc.update(anyString(),eq(2L))).thenReturn(1);policy.demote(2L);
        var sql=org.mockito.ArgumentCaptor.forClass(String.class);verify(jdbc).update(sql.capture(),eq(2L));
        assertThat(sql.getValue()).contains("SET ROLE = 'USER', READ_POLICY_MANAGED = 1", "ROLE = 'OPERATOR'")
                .doesNotContain("PASSWORD", "ENABLED", "ACCOUNT_PERMISSION");
    }
    @Test void missingColumnOrChangedRolePreventsDemotion() {
        var jdbc=mock(JdbcTemplate.class);var policy=new UserReadPolicyStore(jdbc);
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(0);
        assertThatThrownBy(()->policy.demote(2L)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verify(jdbc,never()).update(anyString(),eq(2L));
        when(jdbc.queryForObject(anyString(),eq(Integer.class))).thenReturn(1);
        assertThatThrownBy(()->policy.demote(2L)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
