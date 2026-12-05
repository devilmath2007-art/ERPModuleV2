package jin.boot.erp.service;

import java.util.List;
import java.util.Optional;
import jin.boot.erp.entity.Emp;
import jin.boot.erp.repository.EmpRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import jin.boot.erp.repository.DeptRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

@Service
@Transactional(readOnly = true)
public class EmpService {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;

    private final EmpRepository employees;
    private final DeptRepository departments;
    public EmpService(EmpRepository employees, DeptRepository departments) {
        this.employees = employees;
        this.departments = departments;
    }
    public List<Emp> findAll() { return employees.findAllByOrderByEmpnoAsc(); }
    public Optional<Emp> findById(Integer id) { return employees.findById(id); }

    @Transactional
    public void create(Emp input) {
        validate(input);
        if (employees.existsById(input.getEmpno())) throw new IllegalArgumentException("이미 사용 중인 사원 번호입니다.");
        employees.saveAndFlush(input);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP, jin.boot.erp.audit.AuditEntry.Action.CREATE, input.getEmpno().longValue());
    }

    @Transactional
    public void update(Integer id, Emp input) {
        if (!id.equals(input.getEmpno())) throw new IllegalArgumentException("사원 번호는 변경할 수 없습니다.");
        Emp existing = employees.findById(id).orElseThrow(() -> new IllegalArgumentException("수정할 사원이 없습니다."));
        validate(input);
        existing.setEname(input.getEname()); existing.setJob(input.getJob());
        existing.setMgr(input.getMgr()); existing.setHiredate(input.getHiredate());
        existing.setSal(input.getSal()); existing.setComm(input.getComm());
        existing.setDepartment(input.getDepartment());
        employees.saveAndFlush(existing);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP, jin.boot.erp.audit.AuditEntry.Action.UPDATE, id.longValue());
    }

    @Transactional
    public void delete(Integer id) {
        Emp existing = employees.findById(id).orElseThrow(() -> new IllegalArgumentException("삭제할 사원이 없습니다."));
        employees.delete(existing);
        employees.flush();
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.EMP, jin.boot.erp.audit.AuditEntry.Action.DELETE, id.longValue());
    }

    private void validate(Emp input) {
        Integer id = input.getEmpno();
        if (id == null || id < 1 || id > 9999) throw new IllegalArgumentException("사원 번호는 1~9999 정수로 입력하세요.");
        if (input.getEname() == null || input.getEname().isBlank()) throw new IllegalArgumentException("사원 이름을 입력하세요.");
        checkText(input.getEname(), 10, "이름"); checkText(input.getJob(), 9, "직무");
        if (input.getMgr() != null && (input.getMgr() < 1 || input.getMgr() > 9999))
            throw new IllegalArgumentException("관리자 번호는 1~9999 정수로 입력하세요.");
        checkMoney(input.getSal(), "급여"); checkMoney(input.getComm(), "수당");
        if (input.getHiredate() != null) {
            if (input.getHiredate().getYear() < 1 || input.getHiredate().getYear() > 9999)
                throw new IllegalArgumentException("입사 연도는 1~9999로 입력하세요.");
            input.setHiredate(input.getHiredate().withNano(0));
        }
        Integer deptno = input.getDeptno();
        if (deptno == null) throw new IllegalArgumentException("부서를 선택하세요.");
        input.setDepartment(departments.findById(deptno)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 부서입니다.")));
    }

    private void checkText(String value, int max, String label) {
        if (value != null && value.getBytes(StandardCharsets.UTF_8).length > max)
            throw new IllegalArgumentException(label + "은(는) UTF-8 기준 " + max + "바이트 이내로 입력하세요.");
    }

    private void checkMoney(BigDecimal value, String label) {
        if (value != null && (value.signum() < 0 || value.compareTo(new BigDecimal("99999.99")) > 0 || value.stripTrailingZeros().scale() > 2))
            throw new IllegalArgumentException(label + "은(는) 0~99999.99, 소수 둘째 자리까지 입력하세요.");
    }
}
