package jin.boot.erp.security;

import java.util.Map;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class RegistrationController {
    public record RegisterRequest(String username, String password, String confirmation) {
        @Override public String toString() { return "RegisterRequest[credentials redacted]"; }
    }
    private final RegistrationService service;
    public RegistrationController(RegistrationService service) { this.service = service; }
    @GetMapping("/api/auth/check-username")
    public Map<String, Boolean> available(@RequestParam String username) { return Map.of("available", service.available(username)); }
    @PostMapping("/api/auth/register")
    public ResponseEntity<RegistrationService.AccountStatus> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.status(201).body(service.register(request.username(), request.password(), request.confirmation()));
    }
    @GetMapping("/api/admin/accounts/pending")
    public List<RegistrationService.AccountStatus> pending() { return service.pendingAccounts(); }
    @PostMapping("/api/admin/accounts/{id}/approve")
    public RegistrationService.AccountStatus approve(@PathVariable Long id) { return service.approve(id); }
    @ExceptionHandler(RegistrationService.InvalidRegistration.class)
    public ResponseEntity<?> invalid(RegistrationService.InvalidRegistration error) {
        return ResponseEntity.badRequest().body(Map.of("message", "입력값을 확인하세요.", "fieldErrors", error.errors()));
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<?> status(org.springframework.web.server.ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason() == null ? "요청을 처리하지 못했습니다." : error.getReason()));
    }
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<?> conflict() { return ResponseEntity.status(409).body(Map.of("message", "중복 아이디 또는 변경된 계정 상태를 확인하세요.")); }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public ResponseEntity<?> database() { return ResponseEntity.status(503).body(Map.of("message", "계정 요청을 처리하지 못했습니다. 잠시 후 다시 시도하세요.")); }
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<?> malformed() { return ResponseEntity.badRequest().body(Map.of("message", "회원가입 요청 형식을 확인하세요.")); }
}
