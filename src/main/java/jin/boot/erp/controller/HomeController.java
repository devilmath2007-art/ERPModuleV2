package jin.boot.erp.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.ui.Model;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;

@Controller
public class HomeController {
    private final ObjectMapper mapper;
    public HomeController(ObjectMapper mapper) { this.mapper = mapper; }
    @GetMapping("/")
    public String home(Model model) throws java.io.IOException {
        try (var stream = new ClassPathResource("static/react/.vite/manifest.json").getInputStream()) {
            var entry = mapper.readTree(stream).get("index.html");
            model.addAttribute("script", "/react/" + entry.get("file").asText());
        }
        return "index";
    }
}
