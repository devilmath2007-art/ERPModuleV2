package jin.boot.erp.emp3;

import java.sql.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Guard checks only: mocked JDBC, no Oracle connection or writes. */
class Emp3GrantOracleSafetyTest {
    @Test void explicitAndPrematureImplicitCommitAreBlocked() throws Exception {
        var source=mock(DataSource.class);var raw=mock(Connection.class);when(source.getConnection()).thenReturn(raw);
        when(raw.getAutoCommit()).thenReturn(false);
        var guarded=new Emp3GrantOracleIntegrationTest.RollbackOnlyDataSource(source).getConnection();
        assertThatThrownBy(guarded::commit).isInstanceOf(SQLNonTransientException.class);
        assertThatThrownBy(()->guarded.setAutoCommit(true)).isInstanceOf(SQLNonTransientException.class);
        verify(raw,never()).commit();verify(raw,never()).setAutoCommit(true);
        guarded.rollback();guarded.setAutoCommit(true);verify(raw).rollback();verify(raw).setAutoCommit(true);
    }
    @Test void closingAnUnfinishedTransactionRollsBackBeforeClosing() throws Exception {
        var source=mock(DataSource.class);var raw=mock(Connection.class);when(source.getConnection()).thenReturn(raw);
        when(raw.getAutoCommit()).thenReturn(false);
        var guarded=new Emp3GrantOracleIntegrationTest.RollbackOnlyDataSource(source).getConnection();guarded.close();
        var ordered=inOrder(raw);ordered.verify(raw).rollback();ordered.verify(raw).close();verify(raw,never()).commit();
    }
    @Test void nativeConnectionCannotEscapeTheCommitGuard() throws Exception {
        var source=mock(DataSource.class);var raw=mock(Connection.class);when(source.getConnection()).thenReturn(raw);
        var guarded=new Emp3GrantOracleIntegrationTest.RollbackOnlyDataSource(source).getConnection();
        assertThat(guarded.unwrap(Connection.class)).isSameAs(guarded);
        assertThat(guarded.isWrapperFor(Wrapper.class)).isFalse();
        assertThatThrownBy(()->guarded.unwrap(Wrapper.class)).isInstanceOf(SQLException.class);
        verify(raw,never()).unwrap(any());
    }
}
