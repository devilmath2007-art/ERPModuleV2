package jin.boot.erp.controller;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.service.Emp2Service;
import java.time.LocalDateTime;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.multipart.MultipartFile;
import jin.boot.erp.service.CsvUploadException;
import java.io.IOException;

@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name = "hr.legacy-views-enabled", havingValue = "true")
@Controller
@RequestMapping("/emp2")
public class Emp2Controller {
    private final Emp2Service service;
    public Emp2Controller(Emp2Service service) { this.service = service; }

    @GetMapping
    public String list(@ModelAttribute("query") ScoreQuery query, BindingResult binding, Model model) {
        model.addAttribute("scores", java.util.List.of());
        if (binding.hasErrors()) model.addAttribute("error", "날짜 형식을 확인하세요.");
        else try {
            model.addAttribute("scores", service.findAll(query.getStart(), query.getEnd()));
        } catch (IllegalArgumentException e) { model.addAttribute("error", e.getMessage()); }
        return "emp2/list";
    }

    @GetMapping("/statistics")
    public String statistics(@ModelAttribute("query") ScoreQuery query, BindingResult binding, Model model) {
        if (binding.hasErrors()) model.addAttribute("error", "날짜 또는 기준 점수 형식을 확인하세요.");
        else try {
            model.addAttribute("statistics", service.statistics(query.getStart(), query.getEnd(), query.getBasis(), query.getThreshold()));
        } catch (IllegalArgumentException e) { model.addAttribute("error", e.getMessage()); }
        return "emp2/statistics";
    }

    @GetMapping("/{no}")
    public String detail(@PathVariable Long no, Model model) {
        model.addAttribute("score", service.findById(no).orElse(null));
        return "emp2/detail";
    }

    @GetMapping("/upload")
    public String uploadForm() { return "emp2/upload"; }

    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file, Model model) {
        model.addAttribute("successCount", 0);
        if (file.isEmpty()) {
            model.addAttribute("errors", java.util.List.of("빈 파일입니다."));
            model.addAttribute("failureCount", 0);
            return "emp2/upload";
        }
        try {
            int count=service.importCsv(file.getInputStream());
            model.addAttribute("successCount",count); model.addAttribute("failureCount",0);
        } catch(CsvUploadException e) {
            model.addAttribute("errors",e.getErrors());
            model.addAttribute("failureCount",e.getTotalRows() < 0 ? "산정 불가 (CSV 형식 오류)" : e.getTotalRows());
        } catch(IOException e) {
            model.addAttribute("errors",java.util.List.of("UTF-8 파일을 읽지 못했습니다. 저장하지 않았습니다."));
            model.addAttribute("failureCount","산정 불가");
        } catch(DataAccessException e) {
            model.addAttribute("errors",java.util.List.of("DB 저장을 완료하지 못했습니다. 전체 취소했습니다."));
            model.addAttribute("failureCount","전체 취소");
        }
        return "emp2/upload";
    }

    @GetMapping("/new")
    public String createForm(Model model) {
        Emp2 input = new Emp2(); input.setScoreDate(LocalDateTime.now().withNano(0));
        model.addAttribute("score", input);
        model.addAttribute("editing", false);
        return "emp2/form";
    }

    @PostMapping
    public String create(@ModelAttribute("score") Emp2 input, BindingResult binding, Model model) {
        model.addAttribute("editing", false);
        if (binding.hasErrors()) {
            model.addAttribute("error", "점수 또는 날짜 형식을 확인하세요.");
            return "emp2/form";
        }
        try {
            return "redirect:/emp2/" + service.create(input);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
        } catch (DataAccessException e) {
            input.setNo(null);
            model.addAttribute("error", "저장하지 못했습니다. 입력값, 번호 충돌 또는 동시 변경 여부를 확인하세요.");
        }
        return "emp2/form";
    }

    @GetMapping("/{no}/edit")
    public String editForm(@PathVariable Long no, Model model) {
        var score = service.findById(no);
        if (score.isEmpty()) return detail(no, model);
        model.addAttribute("score", score.get()); model.addAttribute("editing", true);
        return "emp2/form";
    }

    @PostMapping("/{no}")
    public String update(@PathVariable Long no, @ModelAttribute("score") Emp2 input, BindingResult binding, Model model) {
        model.addAttribute("editing", true);
        if (input.getNo() != null && !no.equals(input.getNo())) {
            model.addAttribute("error", "번호는 변경할 수 없습니다.");
        } else if (binding.hasErrors()) {
            model.addAttribute("error", "점수 또는 날짜 형식을 확인하세요.");
        } else {
            try {
                service.update(no, input);
                return "redirect:/emp2/" + no;
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            } catch (DataAccessException e) {
                model.addAttribute("error", "수정하지 못했습니다. 입력값 또는 동시 변경 여부를 확인하세요.");
            }
        }
        input.setNo(no);
        return "emp2/form";
    }

    @PostMapping("/{no}/delete")
    public String delete(@PathVariable Long no, RedirectAttributes redirect) {
        try {
            service.delete(no); redirect.addFlashAttribute("message", "점수를 삭제했습니다.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        } catch (DataAccessException e) {
            redirect.addFlashAttribute("error", "삭제하지 못했습니다. 참조 관계 또는 동시 변경 여부를 확인하세요.");
        }
        return "redirect:/emp2";
    }
}
