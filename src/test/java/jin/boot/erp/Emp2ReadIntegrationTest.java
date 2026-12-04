package jin.boot.erp;

import jin.boot.erp.repository.Emp2Repository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional(readOnly = true)
class Emp2ReadIntegrationTest {
    @Autowired Emp2Repository scores;
    @Autowired JdbcTemplate jdbc;

    @Test void readsExistingScoresAndMissingIdWithoutSequenceConsumption() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var rows = scores.findAllByOrderByNoAsc();
        assertThat(rows).hasSize(jdbc.queryForObject("SELECT COUNT(*) FROM EMP2", Integer.class));
        assertThat(rows).extracting(row -> row.getNo()).containsExactlyElementsOf(
                jdbc.queryForList("SELECT NO FROM EMP2 ORDER BY NO", Long.class));
        for (var row : rows) {
            var expected = jdbc.queryForMap("SELECT NAME, POINT, SCORE_DATE FROM EMP2 WHERE NO = ?", row.getNo());
            assertThat(row.getName()).isEqualTo(expected.get("NAME"));
            assertThat(row.getPoint()).isEqualTo(expected.get("POINT") == null ? null : ((Number) expected.get("POINT")).longValue());
            assertThat(row.getScoreDate()).isEqualTo(jdbc.queryForObject(
                    "SELECT SCORE_DATE FROM EMP2 WHERE NO = ?", java.time.LocalDateTime.class, row.getNo()));
            assertThat(scores.findById(row.getNo())).isPresent();
        }
        long missing = 1L;
        var ids = rows.stream().map(row -> row.getNo()).collect(java.util.stream.Collectors.toSet());
        while (ids.contains(missing)) missing++;
        assertThat(scores.findById(missing)).isEmpty();
    }
}
