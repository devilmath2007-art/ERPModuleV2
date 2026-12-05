package jin.boot.erp;

import jin.boot.erp.audit.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.*;
import static jin.boot.erp.audit.AuditEntry.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditTrailTest {
    AuditStore store=mock(AuditStore.class);
    AuditTrail trail=new AuditTrail(store,mock(JdbcTemplate.class));
    @AfterEach void cleanup(){if(TransactionSynchronizationManager.isSynchronizationActive())TransactionSynchronizationManager.clearSynchronization();TransactionSynchronizationManager.setActualTransactionActive(false);}
    @Test void commitOnlyAndTypedMinimalFields() {
        TransactionSynchronizationManager.setActualTransactionActive(true);TransactionSynchronizationManager.initSynchronization();
        trail.success(Domain.EMP2,Action.CSV_IMPORT,null,2L);
        verifyNoInteractions(store);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        var event=org.mockito.ArgumentCaptor.forClass(AuditEntry.class);verify(store).append(event.capture());
        assertThat(event.getValue().count()).isEqualTo(2L);assertThat(event.getValue().actorId()).isNull();
        assertThat(event.getValue().toString()).doesNotContain("password","cookie","username");
    }
    @Test void rollbackDoesNotAppend() {
        TransactionSynchronizationManager.setActualTransactionActive(true);TransactionSynchronizationManager.initSynchronization();
        trail.success(Domain.DEPT,Action.CREATE,99L);
        TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(store);
    }
    @Test void storeFailureCannotChangeOriginalResult() {
        doThrow(new IllegalStateException("synthetic-sensitive-error")).when(store).append(any());
        assertThatCode(()->trail.success(Domain.ACCOUNT,Action.APPROVE,1L)).doesNotThrowAnyException();
        assertThat(trail.failureCount()).isEqualTo(1);
    }
    @Test void eventRejectsMalformedIdentifiersAndNegativeCounts() {
        assertThatThrownBy(()->new AuditEntry("bad",OffsetDateTime.now(),null,Domain.EMP,Action.UPDATE,1L,Result.SUCCESS,Reason.NONE,UUID.randomUUID().toString(),null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new AuditEntry(UUID.randomUUID().toString(),OffsetDateTime.now(),null,Domain.EMP,Action.UPDATE,1L,Result.SUCCESS,Reason.NONE,UUID.randomUUID().toString(),-1L)).isInstanceOf(IllegalArgumentException.class);
    }
}
