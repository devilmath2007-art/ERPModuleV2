package jin.boot.erp.emp3;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.dao.DataAccessException;
import org.springframework.web.server.ResponseStatusException;
@RestControllerAdvice(assignableTypes=Emp3Controller.class)
public class Emp3Errors {
    @ExceptionHandler(AccessDeniedException.class) ResponseEntity<?> denied(){return ResponseEntity.status(403).body(Map.of("code","EMP3_DENIED"));}
    @ExceptionHandler(ResponseStatusException.class) ResponseEntity<?> status(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("code","EMP3_REQUEST_REJECTED"));}
    @ExceptionHandler({IllegalArgumentException.class,org.springframework.http.converter.HttpMessageNotReadableException.class,org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class}) ResponseEntity<?> invalid(){return ResponseEntity.badRequest().body(Map.of("code","EMP3_INVALID_INPUT"));}
    @ExceptionHandler(DataAccessException.class) ResponseEntity<?> database(){return ResponseEntity.status(409).body(Map.of("code","EMP3_STORAGE_CONFLICT"));}
}
