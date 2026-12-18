package jin.boot.erp.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.ui.Model;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Controller
public class ReactViewController {
    private final ObjectMapper mapper;
    public ReactViewController(ObjectMapper mapper) { this.mapper = mapper; }
    @GetMapping("/DeptSelectView")
    public String department(Model model, Authentication authentication) throws java.io.IOException { return view("dept", model, authentication); }
    @GetMapping("/EmpSelectView")
    public String employees(Model model, Authentication authentication) throws java.io.IOException { return view("emp", model, authentication); }
    @GetMapping("/Emp2SelectView")
    public String scores(Model model, Authentication authentication) throws java.io.IOException { return view("emp2", model, authentication); }
    @GetMapping("/Emp3View")
    public String personnel(Model model, Authentication authentication) throws java.io.IOException { return view("emp3",model,authentication); }
    @org.springframework.beans.factory.annotation.Autowired
    private jin.boot.erp.security.ChatbotUsePolicy chatbotUsePolicy;

    @GetMapping("/Emp3ChatbotView")
    public String chatbot(Model model, Authentication authentication,
                          jakarta.servlet.http.HttpServletRequest request)
            throws java.io.IOException {
        chatbotUsePolicy.require(request.getSession(false));
        return view("chatbot", model, authentication);
    }
    @GetMapping("/AccountPermissionsView")
    public String accountPermissions(Model model, Authentication authentication) throws java.io.IOException { return view("admin", model, authentication); }
    private String view(String page, Model model, Authentication authentication) throws java.io.IOException {
        var authorities = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority()).collect(java.util.stream.Collectors.toSet());
        String domain = page.toUpperCase(java.util.Locale.ROOT);
        boolean allowed = authorities.contains("ROLE_DEVELOPER") || (!page.equals("admin") && ((authorities.contains("ROLE_USER") && authorities.contains(domain + "_READ"))
                || (authorities.contains("ROLE_OPERATOR") && java.util.stream.Stream.of("READ", "CREATE", "UPDATE", "DELETE")
                        .anyMatch(action -> authorities.contains(domain + "_" + action)))));
        if (!allowed && !page.equals("emp3") && !page.equals("chatbot")) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "해당 관리 화면에 접근할 권한이 없습니다.");
        try (var stream = new ClassPathResource("static/react/.vite/manifest.json").getInputStream()) {
            var entry = mapper.readTree(stream).get("index.html");
            model.addAttribute("script", "/react/" + entry.get("file").asText());
            var css = new java.util.ArrayList<String>();
            if (entry.has("css")) for (var file : entry.get("css")) css.add("/react/" + file.asText());
            model.addAttribute("styles", css);
        }
        model.addAttribute("page", page);
        model.addAttribute("title", page.equals("chatbot")?"EMP3 AI 챗봇":page.equals("emp3")?"EMP3 인사·조직":page.equals("admin") ? "계정 권한 관리" : page.equals("emp") ? "사원 관리" : page.equals("emp2") ? "점수 관리" : "부서 관리");
        return "react";
    }
}
