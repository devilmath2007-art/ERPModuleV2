package jin.boot.erp;

import jin.boot.erp.repository.EmpRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional(readOnly = true)
class EmpReadIntegrationTest {
    @Autowired EmpRepository employees;
    @Autowired JdbcTemplate jdbc;

    @Test void mapsEmployeesAndTheirDepartmentsWithoutWriting() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var rows = employees.findAllByOrderByEmpnoAsc();
        assertThat(rows).hasSize(jdbc.queryForObject("SELECT COUNT(*) FROM EMP", Integer.class));
        assertThat(rows).extracting(e -> e.getEmpno()).isSorted();
        for (var row : rows) {
            Integer deptno = jdbc.queryForObject("SELECT DEPTNO FROM EMP WHERE EMPNO = ?", Integer.class, row.getEmpno());
            assertThat(row.getDepartment() == null ? null : row.getDepartment().getDeptno()).isEqualTo(deptno);
        }
    }
}
