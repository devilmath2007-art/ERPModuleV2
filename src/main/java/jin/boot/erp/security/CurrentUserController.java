package jin.boot.erp.security;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
public class CurrentUserController {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private ChatbotUsePolicy chatbot;
    public record CurrentUser(String username, String role, List<String> permissions, boolean chatbotAllowed, String chatbotRevision) {}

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
        var usage = chatbot == null ? java.util.Map.<String,Object>of("allowed",false,"revision","unavailable") : chatbot.view(authentication);
        return new CurrentUser(authentication.getName(), role, permissions, Boolean.TRUE.equals(usage.get("allowed")), usage.get("revision").toString());
    }
}
