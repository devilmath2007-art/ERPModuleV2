package jin.boot.erp.security;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class LoginController {
    private final tools.jackson.databind.ObjectMapper mapper;
    public LoginController(tools.jackson.databind.ObjectMapper mapper) { this.mapper = mapper; }
    @GetMapping("/login")
    public String login() { return "login"; }
    @GetMapping("/register")
    public String register(org.springframework.ui.Model model) throws java.io.IOException {
        try (var stream = new org.springframework.core.io.ClassPathResource("static/react/.vite/manifest.json").getInputStream()) {
            var entry = mapper.readTree(stream).get("index.html");
            model.addAttribute("script", "/react/" + entry.get("file").asText());
            var styles = new java.util.ArrayList<String>();
            if (entry.has("css")) for (var file : entry.get("css")) styles.add("/react/" + file.asText());
            model.addAttribute("styles", styles);
        }
        return "register";
    }
}
