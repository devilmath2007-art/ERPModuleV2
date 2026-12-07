package jin.boot.erp.emp3;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="erp.emp3.enabled",havingValue="true",matchIfMissing=true)
@RequestMapping("/api/emp3/{dataset}")
public class Emp3Controller {
    private final Emp3Service service;private final Emp3EvaluationService evaluations;
    public Emp3Controller(Emp3Service service,Emp3EvaluationService evaluations){this.service=service;this.evaluations=evaluations;}
    @org.springframework.beans.factory.annotation.Autowired private Emp3Workspace workspace;
    @org.springframework.beans.factory.annotation.Autowired private Emp3Analysis analysis;
    @GetMapping("/analysis") public Map<String,Object> analysis(@PathVariable String dataset,@RequestParam String period,@RequestParam(defaultValue="") String employee,@RequestParam(defaultValue="") String compare){return analysis.report(dataset,period,employee,compare);}
    @org.springframework.beans.factory.annotation.Autowired private Emp3Insights insights;
    @GetMapping("/details/{resource}/{record}") public Map<String,Object> detail(@PathVariable String dataset,@PathVariable String resource,@PathVariable String record,@RequestParam LocalDate start,@RequestParam LocalDate end){return analysis.exact(service.detail(dataset,resource,record,start,end));}
    @GetMapping("/observation-summary") public Map<String,Object> observations(@PathVariable String dataset,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestParam(defaultValue="") String after){return insights.observations(dataset,start,end,after);}
    @GetMapping("/manpower") public Map<String,Object> manpower(@PathVariable String dataset,@RequestParam LocalDate asOf,@RequestParam LocalDate start,@RequestParam LocalDate end){return insights.manpower(dataset,asOf,start,end);}
    @GetMapping("/employees/{employee}/contribution-trace") public Map<String,Object> contributionTrace(@PathVariable String dataset,@PathVariable String employee,@RequestParam LocalDate start,@RequestParam LocalDate end){return insights.contributionTrace(dataset,employee,start,end);}
    @PostMapping("/sensitivity") public Map<String,Object> sensitivity(@PathVariable String dataset,@RequestBody Emp3Insights.Scenario request){return insights.sensitivity(dataset,request);}
    @GetMapping("/context") public Map<String,Object> context(@PathVariable String dataset,@RequestParam LocalDate start,@RequestParam LocalDate end){return workspace.context(dataset,start,end);}
    @GetMapping("/chart") public Map<String,Object> chart(@PathVariable String dataset,@RequestParam LocalDate asOf){return workspace.chart(dataset,asOf);}
    @GetMapping("/records/{resource}") public Map<String,Object> list(@PathVariable String dataset,@PathVariable String resource,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestParam(defaultValue="") String after,@RequestParam(defaultValue="50") int limit){return service.list(dataset,resource,start,end,after,limit);}
    @PostMapping("/records/{resource}") public Map<String,Object> append(@PathVariable String dataset,@PathVariable String resource,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3Service.Append request){return service.append(dataset,resource,start,end,request);}
    @GetMapping("/dictionary") public Map<String,Object> dictionary(@PathVariable String dataset,@RequestParam LocalDate start,@RequestParam LocalDate end){return service.dictionary(dataset,start,end);}
    @GetMapping("/appraisals/{appraisal}/preview") public Map<String,Object> preview(@PathVariable String dataset,@PathVariable String appraisal){return evaluations.preview(dataset,appraisal);}
    @GetMapping("/employees/{employee}/economics") public Map<String,Object> economics(@PathVariable String dataset,@PathVariable String employee,@RequestParam LocalDate start,@RequestParam LocalDate end){return analysis.exact(evaluations.economics(dataset,employee,start,end));}
    @PostMapping("/appraisals/{appraisal}/calculate") public Map<String,Object> calculate(@PathVariable String dataset,@PathVariable String appraisal,@RequestBody Emp3EvaluationService.Save request){return evaluations.calculate(dataset,appraisal,request);}
    @PostMapping("/appraisals/{appraisal}/transition") public Map<String,Object> transition(@PathVariable String dataset,@PathVariable String appraisal,@RequestBody Emp3EvaluationService.Transition request){return evaluations.transition(dataset,appraisal,request);}
    @PostMapping("/models") public Map<String,Object> model(@PathVariable String dataset,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3EvaluationService.Model request){return evaluations.model(dataset,start,end,request);}
    @PostMapping("/metrics") public Map<String,Object> metric(@PathVariable String dataset,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3EvaluationService.Metric request){return evaluations.metric(dataset,start,end,request);}
    @PostMapping("/appraisals") public Map<String,Object> appraisal(@PathVariable String dataset,@RequestBody Emp3EvaluationService.Appraisal request){return evaluations.appraisal(dataset,request);}
    @PostMapping("/models/{model}/approve") public Map<String,Object> approveModel(@PathVariable String dataset,@PathVariable String model,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3EvaluationService.Save request){return evaluations.approveModel(dataset,model,start,end,request);}
    @PostMapping("/outcomes/{outcome}/contributions") public Map<String,Object> contributions(@PathVariable String dataset,@PathVariable String outcome,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3EvaluationService.Shares request){return evaluations.contributions(dataset,outcome,start,end,request);}
    @PostMapping("/outcomes/{outcome}/approve") public Map<String,Object> approveOutcome(@PathVariable String dataset,@PathVariable String outcome,@RequestParam LocalDate start,@RequestParam LocalDate end,@RequestBody Emp3EvaluationService.Save request){return evaluations.approveOutcome(dataset,outcome,start,end,request);}
}
