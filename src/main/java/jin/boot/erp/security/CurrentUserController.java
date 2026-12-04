package jin.boot.erp.security;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
public class CurrentUserController {
    public record CurrentUser(String username, String role, List<String> permissions) {}

    @GetMapping("/api/auth/me")
    public CurrentUser currentUser(Authentication authentication) {
        String role = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring(5))
                .findFirst().orElse("");
        var permissions = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .filter(authority -> authority.matches("(DEPT|EMP|EMP2)_(READ|CREATE|UPDATE|DELETE)"))
                .distinct().sorted().toList();
        return new CurrentUser(authentication.getName(), role, permissions);
    }
}
