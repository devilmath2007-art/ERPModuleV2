package jin.boot.erp.security;

import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/accounts/{id}")
public class UserAccountAdminController {
    public record Reads(List<Long> permissionIds) {}
    private final UserAccountAdminService service;
    public UserAccountAdminController(UserAccountAdminService service) { this.service=service; }
    @GetMapping("/read-permissions") public UserAccountAdminService.UserPolicy read(@PathVariable Long id) { return service.read(id); }
    @PutMapping("/read-permissions") public UserAccountAdminService.UserPolicy replace(@PathVariable Long id,@RequestBody Reads body) { return service.replaceReads(id,body.permissionIds()); }
    @PostMapping("/promote") public UserAccountAdminService.UserPolicy promote(@PathVariable Long id) { return service.promote(id); }
    @PostMapping("/demote") public UserAccountAdminService.UserPolicy demote(@PathVariable Long id) { return service.demote(id); }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    ResponseEntity<?> invalid(org.springframework.web.server.ResponseStatusException e) { return ResponseEntity.status(e.getStatusCode()).body(Map.of("message",e.getReason()==null?"요청을 확인하세요.":e.getReason())); }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<?> database() { return ResponseEntity.status(409).body(Map.of("message","계정 권한을 변경하지 못했습니다. 다시 조회하세요.")); }
}
