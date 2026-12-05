package jin.boot.erp.service;

import java.util.List;
import java.util.Optional;
import jin.boot.erp.entity.Dept;
import jin.boot.erp.repository.DeptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import java.nio.charset.StandardCharsets;

@Service
@Transactional(readOnly = true)
public class DeptService {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;

    private final DeptRepository departments;
    private final JdbcTemplate jdbc;

    public DeptService(DeptRepository departments, JdbcTemplate jdbc) {
        this.departments = departments;
        this.jdbc = jdbc;
    }

    public List<Dept> findAll() { return departments.findAllByOrderByDeptnoAsc(); }
    public Optional<Dept> findById(Integer deptno) { return departments.findById(deptno); }

    @Transactional
    public void create(Dept department) {
        validate(department);
        if (departments.existsById(department.getDeptno())) {
            throw new IllegalArgumentException("이미 사용 중인 부서 번호입니다.");
        }
        departments.saveAndFlush(department);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.DEPT, jin.boot.erp.audit.AuditEntry.Action.CREATE, department.getDeptno().longValue());
    }

    @Transactional
    public void update(Integer id, Dept input) {
        if (!id.equals(input.getDeptno())) throw new IllegalArgumentException("부서 번호는 변경할 수 없습니다.");
        validate(input);
        Dept existing = departments.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("수정할 부서가 없습니다."));
        existing.setDname(input.getDname());
        existing.setLoc(input.getLoc());
        departments.saveAndFlush(existing);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.DEPT, jin.boot.erp.audit.AuditEntry.Action.UPDATE, id.longValue());
    }

    @Transactional
    public void delete(Integer id) {
        Dept existing = departments.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("삭제할 부서가 없습니다."));
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM EMP WHERE DEPTNO = ?", Long.class, id);
        if (count != null && count > 0) throw new IllegalArgumentException("소속 사원이 있는 부서는 삭제할 수 없습니다.");
        departments.delete(existing);
        departments.flush();
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.DEPT, jin.boot.erp.audit.AuditEntry.Action.DELETE, id.longValue());
    }

    private void validate(Dept department) {
        Integer id = department.getDeptno();
        if (id == null || id < 1 || id > 99) throw new IllegalArgumentException("부서 번호는 1~99 정수로 입력하세요.");
        checkText(department.getDname(), 14, "부서명");
        checkText(department.getLoc(), 13, "지역");
    }

    private void checkText(String value, int maxBytes, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException(label + "을(를) 입력하세요.");
        if (value.getBytes(StandardCharsets.UTF_8).length > maxBytes)
            throw new IllegalArgumentException(label + "은(는) UTF-8 기준 " + maxBytes + "바이트 이내로 입력하세요.");
    }
}
