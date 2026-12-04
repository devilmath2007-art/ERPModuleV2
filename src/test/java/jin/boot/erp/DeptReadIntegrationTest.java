package jin.boot.erp;

import jin.boot.erp.repository.DeptRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional(readOnly = true)
class DeptReadIntegrationTest {
    @Autowired DeptRepository departments;
    @Autowired JdbcTemplate jdbc;

    @Test
    void mapsExistingDepartmentsWithoutWriting() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var rows = departments.findAllByOrderByDeptnoAsc();
        assertThat(rows).hasSize(jdbc.queryForObject("SELECT COUNT(*) FROM DEPT", Integer.class));
        assertThat(rows).extracting(d -> d.getDeptno()).isSorted();
        if (!rows.isEmpty()) {
            var first = rows.getFirst();
            assertThat(departments.findById(first.getDeptno())).isPresent();
            assertThat(first.getDname()).isEqualTo(jdbc.queryForObject(
                    "SELECT DNAME FROM DEPT WHERE DEPTNO = ?", String.class, first.getDeptno()));
        }
    }
}
