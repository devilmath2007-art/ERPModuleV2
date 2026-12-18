package jin.boot.erp.security;
import java.util.Map;import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/admin/accounts/{id}/chatbot-permission")
public class ChatbotPermissionAdminController {
 private final ChatbotPermissionAdminService service;
 public ChatbotPermissionAdminController(ChatbotPermissionAdminService service){this.service=service;}
 @GetMapping public Map<String,Object> get(@PathVariable long id){return service.get(id);}
 @PutMapping public Map<String,Object> put(@PathVariable long id,@RequestBody ChatbotPermissionAdminService.Update input){return service.update(id,input);}
 @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class) public org.springframework.http.ResponseEntity<?> conflict(){return org.springframework.http.ResponseEntity.status(409).body(Map.of("message","챗봇 권한 변경이 충돌했습니다. 다시 조회하세요."));}
 @ExceptionHandler(org.springframework.dao.DataAccessException.class) public org.springframework.http.ResponseEntity<?> unavailable(){return org.springframework.http.ResponseEntity.status(503).body(Map.of("message","권한 또는 감사 저장소를 확인할 수 없어 변경을 취소했습니다."));}
}
