package jin.boot.erp.emp3;

import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class Emp3AccessGrantAdminController {
    private final Emp3AccessGrantAdminService service;
    public Emp3AccessGrantAdminController(Emp3AccessGrantAdminService service){this.service=service;}
    @GetMapping("/emp3/grant-options") public Map<String,Object> options(@RequestParam(defaultValue="") String dataset){return service.options(dataset);}
    @GetMapping("/accounts/{id}/emp3-grants") public Map<String,Object> list(@PathVariable long id,@RequestParam String dataset){return service.list(id,dataset);}
    @PostMapping("/accounts/{id}/emp3-grants") public Map<String,Object> create(@PathVariable long id,@RequestBody Emp3AccessGrantAdminService.Create request){return service.create(id,request);}
    @PostMapping("/accounts/{id}/emp3-grants/{grantId}/revoke") public Map<String,Object> revoke(@PathVariable long id,@PathVariable String grantId,@RequestBody Emp3AccessGrantAdminService.Revoke request){return service.revoke(id,grantId,request);}
    @PostMapping("/accounts/{id}/emp3-grants/batch") public Map<String,Object> batch(@PathVariable long id,@RequestBody Emp3AccessGrantAdminService.Batch request){return service.batch(id,request);}
    @ExceptionHandler(IllegalArgumentException.class) public org.springframework.http.ResponseEntity<?> invalid(){return org.springframework.http.ResponseEntity.badRequest().body(Map.of("message","권한 입력을 확인하세요."));}
    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class) public org.springframework.http.ResponseEntity<?> duplicate(){return org.springframework.http.ResponseEntity.status(409).body(Map.of("message","동일 요청 또는 권한 변경이 충돌했습니다. 최신 목록을 확인하세요."));}
    @ExceptionHandler(org.springframework.dao.DataAccessException.class) public org.springframework.http.ResponseEntity<?> unavailable(){return org.springframework.http.ResponseEntity.status(503).body(Map.of("message","권한 저장소 또는 감사 상세 구조를 확인할 수 없어 작업을 취소했습니다. 마이그레이션 적용 상태를 확인하세요."));}
}
