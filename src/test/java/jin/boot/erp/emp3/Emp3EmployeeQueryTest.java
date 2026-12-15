package jin.boot.erp.emp3;
import java.time.*;import java.util.*;import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.mock.env.MockEnvironment;
import static org.mockito.Mockito.*;import static org.assertj.core.api.Assertions.*;
class Emp3EmployeeQueryTest {
 @Test void employeeConditionIsBoundAfterExistingScopeAndFieldProtectionAndAudit(){
  var db=mock(JdbcTemplate.class);var policy=mock(Emp3Policy.class);var audit=mock(Emp3Audit.class);var at=LocalDate.parse("2025-01-01");var end=LocalDate.parse("2026-01-01");var scope=new Emp3Policy.Scope(7,null,Set.of("RD"),false,false);
  when(policy.require(anyString(),anyString(),any(),any())).thenReturn(scope);
  when(db.queryForList(anyString(),any(Object[].class))).thenReturn(new ArrayList<>());
  var service=new Emp3Service(db,policy,new Emp3Settings(new MockEnvironment()),audit);
  service.listEmployee("SYN-test","observation",at,end,"",100,"E1");
  verify(db).queryForList(argThat((String sql)->sql.contains("S.ORG_ID IN (?)")&&sql.contains("T.EMPLOYEE_ID=?")&&sql.contains("M.CALC_TYPE<>'ECONOMIC'")&&sql.contains("ORDER BY T.ID FETCH FIRST 101 ROWS ONLY")&&!sql.contains("E1")),eq("SYN-test"),eq(" "),eq("RD"),eq(java.sql.Date.valueOf(at)),eq(java.sql.Date.valueOf(end)),eq(java.sql.Date.valueOf(at)),eq(java.sql.Date.valueOf(end)),eq("E1"));
  verify(policy,times(2)).require("SYN-test","APPRAISAL_READ",at,end);verify(audit).read(7,0);
  assertThatThrownBy(()->service.listEmployee("SYN-test","org",at,end,"",100,"E1")).isInstanceOf(IllegalArgumentException.class);
 }
}
