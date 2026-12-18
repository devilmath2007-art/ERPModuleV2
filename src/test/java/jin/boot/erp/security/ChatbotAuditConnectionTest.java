package jin.boot.erp.security;

import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

/** 실제 JDBC 트랜잭션 관리와 모의 Connection. DB/Oracle에는 접속하지 않는다. */
class ChatbotAuditConnectionTest {
 void scenario(boolean fail)throws Exception {
  var source=mock(DataSource.class);var connection=mock(Connection.class);
  when(source.getConnection()).thenReturn(connection);when(connection.getAutoCommit()).thenReturn(true);
  var assignment=mock(PreparedStatement.class);var auditStatement=mock(PreparedStatement.class);
  var parameters=mock(ParameterMetaData.class);when(parameters.getParameterType(anyInt())).thenReturn(Types.VARCHAR);
  var metadata=mock(DatabaseMetaData.class);when(metadata.getDatabaseProductName()).thenReturn("Mock JDBC");when(metadata.getDriverName()).thenReturn("Mock JDBC Driver");when(connection.getMetaData()).thenReturn(metadata);
  for(var statement:List.of(assignment,auditStatement)){when(statement.getConnection()).thenReturn(connection);when(statement.getParameterMetaData()).thenReturn(parameters);}
  when(connection.prepareStatement(anyString())).thenAnswer(c->c.getArgument(0).toString().contains("ERP_AUDIT_LOG")?auditStatement:assignment);
  when(assignment.executeUpdate()).thenReturn(1);
  if(fail)when(auditStatement.executeUpdate()).thenThrow(new SQLTransientConnectionException("mock audit","08000"));else when(auditStatement.executeUpdate()).thenReturn(1);
  var jdbc=new JdbcTemplate(source);var audit=new ChatbotPermissionAudit(jdbc);var tx=new TransactionTemplate(new DataSourceTransactionManager(source));
  Runnable action=()->tx.executeWithoutResult(status->{jdbc.update("INSERT INTO ACCOUNT_PERMISSION (ID,ACCOUNT_ID,PERMISSION_ID) VALUES (?,?,?)",100,2,999);audit.append(1,2,true,null,100L,UUID.randomUUID().toString(),"a".repeat(64));});
  if(fail){assertThatThrownBy(action::run).isInstanceOf(org.springframework.dao.DataAccessException.class);verify(connection).rollback();verify(connection,never()).commit();}
  else{action.run();verify(connection).commit();verify(connection,never()).rollback();}
  verify(source,times(1)).getConnection();verify(assignment).executeUpdate();verify(auditStatement).executeUpdate();
 }
 @Test void permissionAndAuditCommitOnSameConnection()throws Exception{scenario(false);}
 @Test void auditFailureRollsBackSameConnection()throws Exception{scenario(true);}
}
