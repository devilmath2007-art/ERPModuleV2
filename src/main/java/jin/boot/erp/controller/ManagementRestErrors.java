package jin.boot.erp.controller;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import static org.springframework.http.HttpStatus.*;

@RestControllerAdvice(assignableTypes = { EmpRestController.class, Emp2RestController.class, jin.boot.erp.analytics.AnalyticsController.class })
public class ManagementRestErrors {
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<?> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", e.getReason() == null ? "요청을 처리하지 못했습니다." : e.getReason()));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException e) {
        String m = e.getMessage();
        var status = m.contains("이미 사용") ? CONFLICT
                : m.startsWith("수정할") || m.startsWith("삭제할") ? NOT_FOUND : BAD_REQUEST;
        return ResponseEntity.status(status).body(Map.of("message", m));
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<?> malformed(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", "숫자 또는 날짜 형식을 확인하세요."));
    }
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> database(DataAccessException e) {
        return ResponseEntity.status(CONFLICT).body(Map.of("message", "저장하지 못했습니다. 중복 번호, 부서 참조, 입력 길이 또는 동시 변경 여부를 확인하세요."));
    }
}
