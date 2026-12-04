package jin.boot.erp;

import jin.boot.erp.security.RegistrationPendingStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.*;

class RegistrationPendingStoreTest {
    @Test void missingMigrationFailsClosedAndMarkerAndApprovalUpdateOnlyIntendedColumns() {
        var jdbc = mock(JdbcTemplate.class); var store = new RegistrationPendingStore(jdbc);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(0);
        assertThatThrownBy(store::requireReady).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(1); store.requireReady();
        when(jdbc.update(anyString(), eq(4L))).thenReturn(1); store.markNew(4L); store.approve(4L);
        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(jdbc,times(2)).update(sql.capture(),eq(4L));
        assertThat(sql.getAllValues()).allMatch(s -> !s.contains("PASSWORD") && !s.contains("SET ROLE") && !s.contains("ACCOUNT_PERMISSION"));
        assertThat(sql.getAllValues().get(1)).contains("SET ENABLED = 1, REGISTRATION_PENDING = 0", "ROLE = 'USER'", "ENABLED = 0", "REGISTRATION_PENDING = 1");
    }
    @Test void failedConditionalWriteCannotBeReportedAsSuccessfulApproval() {
        var store = new RegistrationPendingStore(mock(JdbcTemplate.class));
        assertThatThrownBy(() -> store.markNew(4L)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> store.approve(4L)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
