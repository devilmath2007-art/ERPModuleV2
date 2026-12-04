package jin.boot.erp.security;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class PermissionEventsController {
    private final PermissionEvents events;
    public PermissionEventsController(PermissionEvents events) { this.events = events; }
    @GetMapping(value = "/api/auth/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(Authentication authentication, jakarta.servlet.http.HttpServletRequest request, jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        request.setAttribute(PermissionEvents.AUTHORIZED_STREAM, Boolean.TRUE);
        boolean developer = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DEVELOPER"));
        return events.subscribe(authentication.getName(), developer, request.getSession());
    }
}
