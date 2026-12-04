package jin.boot.erp.controller;

import jin.boot.erp.service.DeptService;
import jin.boot.erp.entity.Dept;
import org.springframework.dao.DataAccessException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "hr.legacy-views-enabled", havingValue = "true")
@Controller
@RequestMapping("/dept")
public class DeptController {
    private final DeptService service;

    public DeptController(DeptService service) { this.service = service; }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("departments", service.findAll());
        return "dept/list";
    }

    @GetMapping("/{deptno}")
    public String detail(@PathVariable Integer deptno, Model model) {
        model.addAttribute("department", service.findById(deptno).orElse(null));
        return "dept/detail";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("department", new Dept());
        model.addAttribute("editing", false);
        return "dept/form";
    }

    @GetMapping("/check")
    @ResponseBody
    public ResponseEntity<Map<String, Boolean>> check(@RequestParam Integer deptno) {
        if (deptno < 1 || deptno > 99) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("exists", service.findById(deptno).isPresent()));
    }

    @GetMapping("/{deptno}/edit")
    public String editForm(@PathVariable Integer deptno, Model model) {
        var department = service.findById(deptno);
        if (department.isEmpty()) return detail(deptno, model);
        model.addAttribute("department", department.get());
        model.addAttribute("editing", true);
        return "dept/form";
    }

    @PostMapping
    public String create(@ModelAttribute("department") Dept department, BindingResult binding, Model model) {
        return save(null, department, binding, model);
    }

    @PostMapping("/{deptno}")
    public String update(@PathVariable Integer deptno, @ModelAttribute("department") Dept department,
                         BindingResult binding, Model model) {
        return save(deptno, department, binding, model);
    }

    private String save(Integer id, Dept department, BindingResult binding, Model model) {
        model.addAttribute("editing", id != null);
        if (binding.hasErrors()) {
            model.addAttribute("error", "부서 번호를 올바른 정수로 입력하세요.");
            return "dept/form";
        }
        try {
            if (id == null) service.create(department); else service.update(id, department);
            return "redirect:/dept/" + department.getDeptno();
        } catch (IllegalArgumentException e) {
            if (id == null && e.getMessage().contains("부서 번호")) {
                binding.rejectValue("deptno", "invalid", e.getMessage());
            } else {
                model.addAttribute("error", e.getMessage());
            }
        } catch (DataAccessException e) {
            model.addAttribute("error", "저장하지 못했습니다. 중복 번호, 입력 길이 또는 동시 변경 여부를 확인하세요.");
        }
        return "dept/form";
    }

    @PostMapping("/{deptno}/delete")
    public String delete(@PathVariable Integer deptno, RedirectAttributes redirect) {
        try {
            service.delete(deptno);
            redirect.addFlashAttribute("message", "부서를 삭제했습니다.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (DataAccessException e) {
            redirect.addFlashAttribute("error", "삭제하지 못했습니다. 소속 사원 또는 동시 변경 여부를 확인하세요.");
        }
        return "redirect:/dept";
    }
}
