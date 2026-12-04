package jin.boot.erp.security;

import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AccountPermissionAdminController {
    private final AccountPermissionAdminService service;
    public AccountPermissionAdminController(AccountPermissionAdminService service) { this.service = service; }
    public record SavePermissions(List<Long> permissionIds) {}
    @GetMapping("/accounts")
    public List<AccountPermissionAdminService.AccountSummary> accounts() { return service.accounts(); }
    @GetMapping("/permissions")
    public List<AccountPermissionAdminService.PermissionView> permissions() { return service.permissions(); }
    @GetMapping("/accounts/{id}/permissions")
    public AccountPermissionAdminService.AccountGrants grants(@PathVariable Long id) { return service.grants(id); }
    @PutMapping("/accounts/{id}/permissions")
    public AccountPermissionAdminService.AccountGrants replace(@PathVariable Long id, @RequestBody SavePermissions request) {
        return service.replace(id, request.permissionIds());
    }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public org.springframework.http.ResponseEntity<?> storageFailure() {
        return org.springframework.http.ResponseEntity.status(409).body(
                java.util.Map.of("message", "권한을 저장하지 못했습니다. 동시 변경 또는 데이터베이스 상태를 확인하세요."));
    }
}
