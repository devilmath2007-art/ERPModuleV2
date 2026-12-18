package jin.boot.erp.emp3;

import java.sql.*;import java.time.*;import java.util.*;import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.mockito.Mockito.*;import static org.mockito.ArgumentMatchers.*;import static org.assertj.core.api.Assertions.*;

/** Real JdbcTemplate/DataSourceTransactionManager with mock JDBC connection, not a database. */
class Emp3GrantTransactionConnectionTest {
 void scenario(boolean fail)throws Exception{
  var source=mock(DataSource.class);var connection=mock(Connection.class);
  when(source.getConnection()).thenReturn(connection);when(connection.getAutoCommit()).thenReturn(true);
  var grant=mock(PreparedStatement.class);var header=mock(PreparedStatement.class);var detail=mock(PreparedStatement.class);
  var parameters=mock(ParameterMetaData.class);when(parameters.getParameterType(anyInt())).thenReturn(Types.VARCHAR);
  var database=mock(DatabaseMetaData.class);when(database.getDatabaseProductName()).thenReturn("Mock JDBC");when(database.getDriverName()).thenReturn("Mock JDBC Driver");when(connection.getMetaData()).thenReturn(database);
  for(var prepared:List.of(grant,header,detail)){when(prepared.getConnection()).thenReturn(connection);when(prepared.getParameterMetaData()).thenReturn(parameters);}
  when(connection.prepareStatement(anyString())).thenAnswer(c->{String sql=c.getArgument(0);if(sql.contains("ERP_EMP3_GRANT_AUDIT"))return detail;if(sql.contains("ERP_AUDIT_LOG"))return header;return grant;});
  when(grant.executeUpdate()).thenReturn(1);when(header.executeUpdate()).thenReturn(1);
  if(fail)when(detail.executeUpdate()).thenThrow(new SQLTransientConnectionException("fixture audit unavailable","08000"));else when(detail.executeUpdate()).thenReturn(1);
  var statement=mock(Statement.class);var result=mock(ResultSet.class);var meta=mock(ResultSetMetaData.class);
  when(connection.createStatement()).thenReturn(statement);when(statement.executeQuery(anyString())).thenReturn(result);
  when(result.next()).thenReturn(true,false);when(result.getMetaData()).thenReturn(meta);when(meta.getColumnCount()).thenReturn(1);when(result.getLong(1)).thenReturn(9L);
  var jdbc=new JdbcTemplate(source);var audit=new Emp3GrantAudit(jdbc);var transaction=new TransactionTemplate(new DataSourceTransactionManager(source));
  var g=new Emp3AccessGrantAdminService.Grant("g","d",1L,"HR_PROFILE_READ","ORG","ORG",LocalDate.parse("2025-01-01"),null);
  Runnable action=()->transaction.executeWithoutResult(status->{jdbc.update("INSERT INTO E3_ACCESS_GRANT (ID) VALUES (?)","g");audit.append(new Emp3GrantAudit.Change(UUID.randomUUID().toString(),"a".repeat(64),1,1,"GRANT",null,g,"모의 트랜잭션 검증"));});
  if(fail){assertThatThrownBy(action::run).isInstanceOf(org.springframework.dao.DataAccessException.class);verify(connection).rollback();verify(connection,never()).commit();}
  else{action.run();verify(connection).commit();verify(connection,never()).rollback();}
  verify(source,times(1)).getConnection();verify(grant).executeUpdate();verify(header).executeUpdate();verify(detail).executeUpdate();
 }
 @Test void grantAndBothAuditInsertsUseOneConnectionAndCommitTogether()throws Exception{scenario(false);}
 @Test void detailFailureRollsBackTheSameConnectionWithoutIndependentAuditCommit()throws Exception{scenario(true);}
 @Test void invalidBeforeAfterImagesAndTargetMismatchAreRejectedBeforeStorage(){
  var g=new Emp3AccessGrantAdminService.Grant("g","d",1L,"HR_PROFILE_READ","ORG","ORG",LocalDate.parse("2025-01-01"),null);
  assertThatThrownBy(()->new Emp3GrantAudit.Change(UUID.randomUUID().toString(),"a".repeat(64),1,1,"GRANT",g,g,"모의 사유")).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->new Emp3GrantAudit.Change(UUID.randomUUID().toString(),"a".repeat(64),1,2,"REVOKE",g,null,"모의 사유")).isInstanceOf(IllegalArgumentException.class);
 }
}
