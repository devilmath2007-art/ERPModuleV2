package jin.boot.erp.controller;

import jin.boot.erp.service.EmpService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import jin.boot.erp.entity.Emp;
import jin.boot.erp.service.DeptService;
import org.springframework.dao.DataAccessException;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "hr.legacy-views-enabled", havingValue = "true")
@Controller
@RequestMapping("/emp")
public class EmpController {
    private final EmpService service;
    private final DeptService departments;
    public EmpController(EmpService service, DeptService departments) {
        this.service = service;
        this.departments = departments;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("employees", service.findAll());
        return "emp/list";
    }

    @GetMapping("/{empno}")
    public String detail(@PathVariable Integer empno, Model model) {
        model.addAttribute("employee", service.findById(empno).orElse(null));
        return "emp/detail";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        model.addAttribute("employee", new Emp());
        return form(model, false);
    }

    @GetMapping("/{empno}/edit")
    public String editForm(@PathVariable Integer empno, Model model) {
        var employee = service.findById(empno);
        if (employee.isEmpty()) return detail(empno, model);
        model.addAttribute("employee", employee.get());
        return form(model, true);
    }

    private String form(Model model, boolean editing) {
        model.addAttribute("editing", editing);
        model.addAttribute("departments", departments.findAll());
        return "emp/form";
    }

    @PostMapping
    public String create(@ModelAttribute("employee") Emp employee, BindingResult binding, Model model) {
        return save(null, employee, binding, model);
    }

    @PostMapping("/{empno}")
    public String update(@PathVariable Integer empno, @ModelAttribute("employee") Emp employee, BindingResult binding, Model model) {
        return save(empno, employee, binding, model);
    }

    private String save(Integer id, Emp employee, BindingResult binding, Model model) {
        if (binding.hasErrors()) {
            model.addAttribute("error", "숫자 또는 날짜 형식이 올바르지 않습니다.");
            return form(model, id != null);
        }
        try {
            if (id == null) service.create(employee); else service.update(id, employee);
            return "redirect:/emp/" + employee.getEmpno();
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
        } catch (DataAccessException e) {
            model.addAttribute("error", "저장하지 못했습니다. 사원 번호 중복, 부서 참조 또는 동시 변경 여부를 확인하세요.");
        }
        return form(model, id != null);
    }

    @PostMapping("/{empno}/delete")
    public String delete(@PathVariable Integer empno, RedirectAttributes redirect) {
        try {
            service.delete(empno);
            redirect.addFlashAttribute("message", "사원을 삭제했습니다.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (DataAccessException e) {
            redirect.addFlashAttribute("error", "삭제하지 못했습니다. 참조 관계 또는 동시 변경 여부를 확인하세요.");
        }
        return "redirect:/emp";
    }
}
