package jin.boot.erp.security;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

/** 미적용 스키마에서도 기존 JPA Account 조회/로그인을 보호하기 위한 승인 표시 전용 접근. */
@Repository
public class RegistrationPendingStore {
    private final JdbcTemplate jdbc;
    public RegistrationPendingStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public void requireReady() {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'REGISTRATION_PENDING'", Integer.class);
        if (count == null || count != 1) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "회원가입·승인 DB 준비가 필요합니다. 관리자에게 문의하세요.");
    }
    public void markNew(Long id) {
        if (jdbc.update("UPDATE ACCOUNT SET REGISTRATION_PENDING = 1 WHERE ID = ? AND ROLE = 'USER' AND ENABLED = 0 AND REGISTRATION_PENDING = 0", id) != 1)
            throw new org.springframework.dao.DataIntegrityViolationException("승인 대기 표시를 저장하지 못했습니다.");
    }
    public List<Long> pendingIds() {
        return jdbc.queryForList("SELECT ID FROM ACCOUNT WHERE ROLE = 'USER' AND ENABLED = 0 AND REGISTRATION_PENDING = 1 ORDER BY ID", Long.class);
    }
    public boolean isPending(Long id) {
        return Integer.valueOf(1).equals(jdbc.queryForObject("SELECT REGISTRATION_PENDING FROM ACCOUNT WHERE ID = ?", Integer.class, id));
    }
    public void approve(Long id) {
        if (jdbc.update("UPDATE ACCOUNT SET ENABLED = 1, REGISTRATION_PENDING = 0 WHERE ID = ? AND ROLE = 'USER' AND ENABLED = 0 AND REGISTRATION_PENDING = 1", id) != 1)
            throw new org.springframework.dao.DataIntegrityViolationException("승인 상태가 변경되었습니다. 다시 조회하세요.");
    }
}
