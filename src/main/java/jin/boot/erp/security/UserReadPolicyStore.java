package jin.boot.erp.security;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Repository
public class UserReadPolicyStore {
    public static final List<String> READ_CODES = List.of("DEPT_READ", "EMP_READ", "EMP2_READ");
    private final JdbcTemplate jdbc;
    private volatile boolean columnReady;
    public UserReadPolicyStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    private boolean ready() {
        if (!columnReady) columnReady = Integer.valueOf(1).equals(jdbc.queryForObject(
                "SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'READ_POLICY_MANAGED'", Integer.class));
        return columnReady;
    }
    public void requireReady() {
        if (!ready()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "USER 조회 권한 초기화 SQL 적용이 필요합니다.");
    }
    public boolean isManaged(Long id) {
        // 마이그레이션 전 초기 USER의 기존 전체 조회를 보존한다. 개별 설정 저장은 이 상태에서 금지한다.
        return ready() && Integer.valueOf(1).equals(jdbc.queryForObject("SELECT READ_POLICY_MANAGED FROM ACCOUNT WHERE ID = ?", Integer.class, id));
    }
    public void manage(Long id) {
        requireReady();
        if (jdbc.update("UPDATE ACCOUNT SET READ_POLICY_MANAGED = 1 WHERE ID = ? AND ROLE = 'USER'", id) != 1)
            throw new org.springframework.dao.DataIntegrityViolationException("USER 상태가 변경되었습니다.");
    }
    public void promote(Long id) {
        if (jdbc.update("UPDATE ACCOUNT SET ROLE = 'OPERATOR' WHERE ID = ? AND ROLE = 'USER' AND ENABLED = 1", id) != 1)
            throw new org.springframework.dao.DataIntegrityViolationException("승급할 USER 상태가 변경되었습니다.");
    }
    public void demote(Long id) {
        requireReady();
        // READ가 없는 경우에도 USER 기본 전체 조회로 되돌아가지 않도록 관리 상태를 함께 확정한다.
        if (jdbc.update("UPDATE ACCOUNT SET ROLE = 'USER', READ_POLICY_MANAGED = 1 WHERE ID = ? AND ROLE = 'OPERATOR'", id) != 1)
            throw new org.springframework.dao.DataIntegrityViolationException("강등할 OPERATOR 상태가 변경되었습니다.");
    }
}
