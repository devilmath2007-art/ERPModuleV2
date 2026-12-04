package jin.boot.erp.controller;

import jin.boot.erp.entity.Emp;
import jin.boot.erp.service.EmpService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/emp")
public class EmpRestController {
    private final EmpService service;
    public EmpRestController(EmpService service) { this.service = service; }

    public record Employee(Integer empno, String ename, String job, Integer mgr, LocalDateTime hiredate,
                           BigDecimal sal, BigDecimal comm, Integer deptno) {
        static Employee from(Emp e) {
            return new Employee(e.getEmpno(), e.getEname(), e.getJob(), e.getMgr(), e.getHiredate(), e.getSal(), e.getComm(), e.getDeptno());
        }
    }
    @GetMapping("/selectAll")
    public List<Employee> all() { return service.findAll().stream().map(Employee::from).toList(); }
    @GetMapping("/select/{empno}")
    public Employee one(@PathVariable Integer empno) { return Employee.from(required(empno)); }
    private Emp required(Integer id) {
        checkId(id);
        return service.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "해당 사원이 없습니다."));
    }
    private void checkId(Integer id) {
        if (id == null || id < 1 || id > 9999) throw new ResponseStatusException(BAD_REQUEST, "사원 번호는 1~9999 정수로 입력하세요.");
    }
    @GetMapping("/check")
    public ResponseEntity<Map<String, Boolean>> check(@RequestParam Integer empno) {
        checkId(empno);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(Map.of("exists", service.findById(empno).isPresent()));
    }
    @PostMapping("/insert")
    public ResponseEntity<Employee> create(@RequestBody Emp emp) {
        service.create(emp);
        return ResponseEntity.status(CREATED).body(Employee.from(emp));
    }
    @PutMapping("/update/{empno}")
    public Employee update(@PathVariable Integer empno, @RequestBody Emp emp) {
        required(empno);
        if (emp.getEmpno() != null && !empno.equals(emp.getEmpno()))
            throw new ResponseStatusException(BAD_REQUEST, "사원 번호는 변경할 수 없습니다.");
        emp.setEmpno(empno);
        service.update(empno, emp);
        return Employee.from(emp);
    }
    @DeleteMapping("/delete/{empno}")
    public ResponseEntity<Void> delete(@PathVariable Integer empno) {
        required(empno);
        service.delete(empno);
        return ResponseEntity.noContent().build();
    }
}
