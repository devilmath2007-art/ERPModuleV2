package jin.boot.erp.controller;

import jin.boot.erp.entity.Dept;
import jin.boot.erp.service.DeptService;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/dept")
public class DeptRestController {
    private final DeptService service;
    public DeptRestController(DeptService service) { this.service = service; }

    @GetMapping("/selectAll")
    public List<Dept> all() { return service.findAll(); }

    @GetMapping("/check")
    public ResponseEntity<java.util.Map<String, Boolean>> check(@RequestParam Integer deptno) {
        checkId(deptno);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(java.util.Map.of("exists", service.findById(deptno).isPresent()));
    }

    @GetMapping("/select/{deptno}")
    public Dept one(@PathVariable Integer deptno) {
        checkId(deptno);
        return service.findById(deptno).orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "해당 부서가 없습니다."));
    }

    @PostMapping("/insert")
    public ResponseEntity<Dept> create(@RequestBody Dept dept) {
        validate(dept);
        if (service.findById(dept.getDeptno()).isPresent()) throw new ResponseStatusException(CONFLICT, "이미 사용 중인 부서 번호입니다.");
        service.create(dept);
        return ResponseEntity.status(CREATED).body(dept);
    }

    @PutMapping("/update/{deptno}")
    public Dept update(@PathVariable Integer deptno, @RequestBody Dept dept) {
        checkId(deptno);
        if (dept.getDeptno() != null && !deptno.equals(dept.getDeptno()))
            throw new ResponseStatusException(BAD_REQUEST, "부서 번호는 변경할 수 없습니다.");
        dept.setDeptno(deptno);
        validate(dept);
        one(deptno);
        service.update(deptno, dept);
        return dept;
    }

    @DeleteMapping("/delete/{deptno}")
    public ResponseEntity<Void> delete(@PathVariable Integer deptno) {
        one(deptno);
        service.delete(deptno);
        return ResponseEntity.noContent().build();
    }

    private void checkId(Integer id) {
        if (id == null || id < 1 || id > 99) throw new ResponseStatusException(BAD_REQUEST, "부서 번호는 1~99 정수로 입력하세요.");
    }

    private void validate(Dept dept) {
        checkId(dept.getDeptno());
        checkText(dept.getDname(), 14, "부서명");
        checkText(dept.getLoc(), 13, "지역");
    }

    private void checkText(String value, int max, String label) {
        if (value == null || value.isBlank()) throw new ResponseStatusException(BAD_REQUEST, label + "을(를) 입력하세요.");
        if (value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > max)
            throw new ResponseStatusException(BAD_REQUEST, label + "은(는) UTF-8 기준 " + max + "바이트 이내로 입력하세요.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> invalid(IllegalArgumentException e) {
        String message = e.getMessage();
        var status = message.contains("이미 사용") || message.contains("소속 사원") ? CONFLICT
                : message.contains("없습니다") ? NOT_FOUND : BAD_REQUEST;
        return ResponseEntity.status(status).body(message);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> constraint(DataIntegrityViolationException e) {
        return ResponseEntity.status(CONFLICT).body("중복 부서 번호 또는 소속 사원 제약조건을 확인하세요.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<String> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(e.getReason());
    }
}
