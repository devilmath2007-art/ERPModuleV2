
package jin.boot.erp.emp3;

import jakarta.servlet.http.HttpSession;
import java.time.*;
import java.util.*;
import jin.boot.erp.analytics.AnalyticsClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import static org.springframework.http.HttpStatus.*;

/** I01 direct primary headcount only. Python interpretations never authorize work. */
@RestController
@RequestMapping("/api/chatbot/emp-count")
public class EmpCountChatbot {
    private final Emp3Service service;
    private final Emp3Workspace workspace;
    private final AnalyticsClient python;
    private final boolean enabled;
    @org.springframework.beans.factory.annotation.Autowired private Emp3EmployeeReport employeeReports;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private jin.boot.erp.security.ChatbotUsePolicy chatbotUse;
    private jin.boot.erp.security.ChatbotUsePolicy.Access requireUsage(HttpSession session) {
        if (chatbotUse == null) { jin.boot.erp.security.ChatbotSessions.clear(session); throw new AccessDeniedException("Chatbot permission unavailable"); }
        return chatbotUse.require(session);
    }
    private static final String SESSION = "I01_COUNT";

    public EmpCountChatbot(
            Emp3Service service,
            Emp3Workspace workspace,
            AnalyticsClient python,
            @Value("${ERP_CHATBOT_ENABLED:false}") boolean enabled
    ) {
        this.service = service;
        this.workspace = workspace;
        this.python = python;
        this.enabled = enabled;
    }

    public record Request(
            String dataset,
            LocalDate asOf,
            String message,
            long revision,
            String employeeId
    ) {public Request(String dataset,LocalDate asOf,String message,long revision){this(dataset,asOf,message,revision,null);}}

    static final class State {
        final String owner, dataset, version = UUID.randomUUID().toString();
        final LocalDate asOf;
        final Emp3Policy.Scope scope;
        final List<Map<String, String>> organizations;
        final List<String> messages = new ArrayList<>();
        long revision;
        List<Map<String,Object>> employeeChoices=List.of();
        String employeeOrg="",employeeQuery="";
        LocalDate employeeAsOf;
        Emp3Policy.Scope employeeScope;
        String employeeIntent="EMP_REPORT",lastEmployee="",lastOrg="";
        LocalDate employeeStart,employeeEnd,lastAt,lastStart,lastEnd;
        int employeeQuestions;
        int employeeInterpretationBudget;

        State(
                String owner,
                String dataset,
                LocalDate asOf,
                Emp3Policy.Scope scope,
                List<Map<String, String>> orgs
        ) {
            this.owner = owner;
            this.dataset = dataset;
            this.asOf = asOf;
            this.scope = scope;
            this.organizations = List.copyOf(orgs);
        }
    }

    @PostMapping("/reset")
    public ResponseEntity<?> reset(HttpSession session) {
        var auth = SecurityContextHolder.getContext().getAuthentication();

        // DEVELOPER and OPERATOR only.
        if (auth == null
                || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(a ->
                "ROLE_DEVELOPER".equals(a.getAuthority())
                        || "ROLE_OPERATOR".equals(a.getAuthority()))) {
            jin.boot.erp.security.ChatbotSessions.clear(session);
            throw new AccessDeniedException("I01 denied");
        }

        synchronized (session) {
            var usage = requireUsage(session);
            session.removeAttribute(SESSION);
            if (!usage.revision().equals(requireUsage(session).revision())) {
                jin.boot.erp.security.ChatbotSessions.clear(session);
                throw new jin.boot.erp.security.ChatbotUsePolicy.Invalidated(CONFLICT);
            }
            return ResponseEntity.ok()
                    .cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(Map.of("status", "RESET", "revision", 0));
        }
    }

    @PostMapping
    public ResponseEntity<?> turn(
            @RequestBody Request request,
            HttpSession session
    ) {
        synchronized (session) {
            try {
                var usage = requireUsage(session);
                var result = process(request, session);
                if (!usage.revision().equals(requireUsage(session).revision())) {
                    jin.boot.erp.security.ChatbotSessions.clear(session);
                    throw new jin.boot.erp.security.ChatbotUsePolicy.Invalidated(CONFLICT);
                }
                return ResponseEntity.ok()
                        .cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(result);
            } catch (AccessDeniedException denied) {
                jin.boot.erp.security.ChatbotSessions.clear(session);
                throw denied;
            }
            // Dependency failure leaves the previous confirmed transcript/revision intact.
        }
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> process(Request request, HttpSession session) {
        requireUsage(session);
        var auth = SecurityContextHolder.getContext().getAuthentication();

        // Server-side role check, including direct invocation outside URL filtering.
        if (auth == null
                || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(a ->
                "ROLE_DEVELOPER".equals(a.getAuthority())
                        || "ROLE_OPERATOR".equals(a.getAuthority()))) {
            throw new AccessDeniedException("I01 denied");
        }

        if (!enabled) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "I01 disabled");
        }

        if (request == null
                || request.message() == null
                || request.message().isBlank()
                || request.message().length() > 1000
                || request.revision() < 0) {
            throw new IllegalArgumentException("Invalid request");
        }

        if (request.dataset() == null || request.asOf() == null) {
            return Map.of(
                    "status", "CLARIFICATION_REQUIRED",
                    "missing_required", List.of("dataset", "asOf"),
                    "revision", request.revision()
            );
        }

        Emp3Service.id(request.dataset());
        LocalDate end = request.asOf().plusDays(1);

        var policy = service.policy();
        var access = policy.require(
                request.dataset(),
                "HR_PROFILE_READ",
                request.asOf(),
                end
        );

        var state = (State) session.getAttribute(SESSION);

        if (state != null
                && (!state.owner.equals(auth.getName())
                || !state.scope.equals(access))) {
            session.removeAttribute(SESSION);
            throw new ResponseStatusException(CONFLICT, "Context invalidated");
        }

        if (request.revision() != (state == null ? 0 : state.revision)) {
            throw new ResponseStatusException(CONFLICT, "Stale revision");
        }

        if (state != null
                && (!state.dataset.equals(request.dataset())
                || !state.asOf.equals(request.asOf()))) {
            throw new ResponseStatusException(
                    CONFLICT, "Explicit new context required"
            );
        }

        // Existing scoped, audited organization list.
        // No employee/chart data is sent to Python.
        List<Map<String, String>> orgs = workspace
                .rows(request.dataset(), "org", request.asOf())
                .stream()
                .map(o -> Map.of(
                        "id", o.get("ID").toString(),
                        "name", o.get("NAME").toString()
                ))
                .toList();

        if (orgs.isEmpty()) {
            throw new AccessDeniedException("I01 denied");
        }

        if (state == null) {
            state = new State(
                    auth.getName(),
                    request.dataset(),
                    request.asOf(),
                    access,
                    orgs
            );
        } else if (!state.organizations.equals(orgs)) {
            session.removeAttribute(SESSION);
            throw new ResponseStatusException(CONFLICT, "Candidates changed");
        }

        if (state.messages.size() >= 16) {
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "Turn limit");
        }

        if(state.employeeQuestions+state.employeeInterpretationBudget>3){finish(state,request.message(),session);return Map.of("status","CLARIFICATION_LIMIT","revision",state.revision,"message","직원 확인 한도에 도달했습니다. 새 대화를 시작해 주세요.");}
        if(request.employeeId()!=null||!state.employeeChoices.isEmpty()){
            String selection=request.employeeId()!=null?request.employeeId():request.message().trim();
            var matches=state.employeeChoices.stream().filter(e->selection.equals(e.get("id"))||selection.equals(e.get("code"))).toList();
            if(request.employeeId()!=null&&matches.size()!=1)throw new AccessDeniedException("Invalid employee selection");
            if(!state.employeeChoices.isEmpty()&&!state.employeeScope.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.employeeAsOf,state.employeeAsOf.plusDays(1))))throw new AccessDeniedException("Employee date scope changed");
            if(matches.size()==1){
                var current=employeeReports.candidates(state.dataset,state.employeeAsOf,state.employeeOrg,state.employeeQuery);
                if(!current.equals(state.employeeChoices)){session.removeAttribute(SESSION);throw new ResponseStatusException(CONFLICT,"Employee candidates changed");}
                return employeeResult(state,session,request.message(),matches.getFirst().get("id").toString(),state.employeeOrg,state.employeeAsOf,state.employeeStart,state.employeeEnd,state.employeeIntent,state.employeeScope);
            }

        }

        var messages = new ArrayList<>(state.messages);
        messages.add(request.message());

        String requestId = UUID.randomUUID().toString();

        var value = python.interpret(Map.of(
                "requestId", requestId,
                "dataset", state.dataset,
                "defaultAsOf", state.asOf.toString(),
                "businessDate", LocalDate.now(
                        ZoneId.of("Asia/Seoul")
                ).toString(),
                "candidateVersion", state.version,
                "organizations", state.organizations,
                "messages", messages
        ));

        validate(value, requestId, state);

        // Reauthorize after interpretation, immediately before the business read.
        if (!access.equals(policy.require(
                state.dataset,
                "HR_PROFILE_READ",
                state.asOf,
                end
        ))) {
            throw new AccessDeniedException("I01 scope changed");
        }

        String status = value.get("status").asText();

        if(!state.employeeChoices.isEmpty()&&Set.of("TARGET_UNRESOLVED","WELCOME").contains(status)&&strings(value.get("operations")).isEmpty()){
            if(!state.employeeScope.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.employeeAsOf,state.employeeAsOf.plusDays(1))))throw new AccessDeniedException("Employee scope changed");
            state.employeeQuestions++;boolean limit=state.employeeQuestions+state.employeeInterpretationBudget>3;if(limit)state.employeeChoices=List.of();
            finish(state,request.message(),session);
            return Map.of("status",limit?"CLARIFICATION_LIMIT":"EMPLOYEE_LIST_RESULT","revision",state.revision,"dataset",state.dataset,"asOf",state.employeeAsOf,"employees",state.employeeChoices,"complete",true,"message",limit?"직원 확인 한도에 도달했습니다. 새 대화를 시작해 주세요.":"목록에서 직원을 선택하거나 직원 코드를 입력해 주세요.");
        }
        if (!status.equals("ANALYSIS_READY")) {
            if(!Set.of("ASK_SWITCH_CONFIRMATION","RESUME_PREVIOUS").contains(status)){state.lastEmployee="";state.lastOrg="";state.lastAt=null;state.lastStart=null;state.lastEnd=null;state.employeeChoices=List.of();}
            finish(state, request.message(), session);
            return Map.of(
                    "status", status,
                    "revision", state.revision,
                    "budget_used", value.get("budget_used").asInt(),
                    "max_clarifications", 3,
                    "missing_required", strings(value.get("missing_required")),
                    "message", value.get("message").asText().replace("직접 주 소속 HEADCOUNT","직접 주 소속 인원").replace("HEADCOUNT","직접 소속 인원").replace("COUNT","인원 조회").replace("LIST","목록 조회")
            );
        }

        if(Set.of("EMP_REPORT","EMP_LIST","EMP_TREND","DEPT_STATS","DEPT_PERFORMANCE").contains(value.path("intent").asText())){
            String intent=value.path("intent").asText();
            boolean department=Set.of("DEPT_STATS","DEPT_PERFORMANCE").contains(intent);
            if(!strings(value.get("operations")).equals(List.of("LIST"))||!strings(value.get("measures")).isEmpty()||!strings(value.get("missing_required")).isEmpty()||value.get("organizations").size()>1)throw new ResponseStatusException(BAD_GATEWAY,"Invalid lookup interpretation");
            String query=value.get("employee_query").asText();boolean follow=query.equals("@CURRENT")&&(!department||value.get("organizations").isEmpty());
            LocalDate reportAt=value.get("as_of").isNull()?(follow&&state.lastAt!=null?state.lastAt:state.asOf):LocalDate.parse(value.get("as_of").asText());
            var reportAccess=policy.require(state.dataset,"HR_PROFILE_READ",reportAt,reportAt.plusDays(1));
            LocalDate from=null,to=null;
            if(value.has("query_period")){var dates=strings(value.get("query_period"));if(dates.size()!=2)throw new ResponseStatusException(BAD_GATEWAY,"Invalid query period");from=LocalDate.parse(dates.get(0));to=LocalDate.parse(dates.get(1));Emp3Service.window(from,to);if(to.isAfter(reportAt.plusDays(1)))throw new IllegalArgumentException("Query period exceeds reference date");}
            else if(follow&&value.get("organizations").isEmpty()&&(value.get("as_of").isNull()||reportAt.equals(state.lastAt))){from=state.lastStart;to=state.lastEnd;}
            String selectedOrg="";
            if(!value.get("organizations").isEmpty()){
                var selected=value.get("organizations").get(0);
                if(selected.size()!=2||!state.dataset.equals(selected.path("dataset").asText())||!access.organizations().contains(selected.path("id").asText())||!reportAccess.organizations().contains(selected.path("id").asText()))throw new AccessDeniedException("Invalid organization");
                selectedOrg=selected.path("id").asText();
            }
            if(follow){
                if(department)selectedOrg=state.lastOrg;
                else {query=state.lastEmployee;if(selectedOrg.isEmpty())selectedOrg=state.lastOrg;}
                if((department?selectedOrg:query).isEmpty()){finish(state,request.message(),session);return Map.of("status","TARGET_UNRESOLVED","revision",state.revision,"message","먼저 조회할 직원 또는 부서를 확정해 주세요.");}
            }else{state.lastEmployee="";state.lastOrg="";state.lastAt=null;state.lastStart=null;state.lastEnd=null;}
            if(department){
                if(selectedOrg.isEmpty())throw new AccessDeniedException("Select an authorized organization");
                var result=intent.equals("DEPT_PERFORMANCE")?employeeReports.performance(state.dataset,reportAt,selectedOrg,from==null?reportAt.withDayOfYear(1):from,to==null?reportAt.plusDays(1):to):employeeReports.analysis(state.dataset,reportAt,"",selectedOrg,from==null?reportAt.withDayOfYear(1):from,to==null?reportAt.plusDays(1):to,false);
                if(!reportAccess.equals(policy.require(state.dataset,"HR_PROFILE_READ",reportAt,reportAt.plusDays(1))))throw new AccessDeniedException("Organization scope changed");
                remember(state,"",selectedOrg,reportAt,from,to);state.employeeChoices=List.of();finish(state,request.message(),session);
                return Map.of("status","EMP3_ANALYSIS_RESULT","revision",state.revision,"analysis",result);
            }
            var candidates=employeeReports.candidates(state.dataset,reportAt,selectedOrg,query);
            if(!reportAccess.equals(policy.require(state.dataset,"HR_PROFILE_READ",reportAt,reportAt.plusDays(1))))throw new AccessDeniedException("Employee date scope changed");
            if(!access.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.asOf,end)))throw new AccessDeniedException("Employee scope changed");
            if(candidates.size()==1&&!intent.equals("EMP_LIST"))return employeeResult(state,session,request.message(),candidates.getFirst().get("id").toString(),selectedOrg,reportAt,from,to,intent,reportAccess);
            state.employeeQuestions=1;state.employeeInterpretationBudget=value.get("budget_used").asInt();
            if(state.employeeQuestions+state.employeeInterpretationBudget>3){state.employeeChoices=List.of();finish(state,request.message(),session);return Map.of("status","CLARIFICATION_LIMIT","revision",state.revision,"message","직원 확인 한도에 도달했습니다. 새 대화를 시작해 주세요.");}
            state.employeeChoices=List.copyOf(candidates);state.employeeOrg=selectedOrg;state.employeeQuery=query;state.employeeAsOf=reportAt;state.employeeScope=reportAccess;state.employeeStart=from;state.employeeEnd=to;state.employeeIntent=intent.equals("EMP_LIST")?"EMP_REPORT":intent;
            finish(state,request.message(),session);
            return Map.of("status","EMPLOYEE_LIST_RESULT","revision",state.revision,"dataset",state.dataset,"asOf",reportAt,"employees",candidates,"complete",true,"message",candidates.isEmpty()?"해당 조건의 조회 가능한 직원 자료가 없습니다.":"보고할 직원을 선택해 주세요. 직원 코드로 답해도 됩니다.");
        }

        if ("DEPT_LIST".equals(value.path("intent").asText())) {
            // Python organizations means selected IDs, not the authorized candidate snapshot.
            if (!strings(value.get("operations")).equals(List.of("LIST"))
                    || !strings(value.get("measures")).isEmpty()
                    || !strings(value.get("missing_required")).isEmpty()
                    || value.get("organizations").size() > 1
                    || !(value.get("as_of").isNull()
                    || value.get("as_of").isString() && state.asOf.toString().equals(value.get("as_of").asText()))) {
                throw new ResponseStatusException(BAD_GATEWAY, "Invalid organization list interpretation");
            }
            String selectedId = null;
            if (!value.get("organizations").isEmpty()) {
                var selectedOrg = value.get("organizations").get(0);
                if (!selectedOrg.isObject() || selectedOrg.size() != 2
                        || !selectedOrg.path("dataset").isString() || !state.dataset.equals(selectedOrg.path("dataset").asText())
                        || !selectedOrg.path("id").isString()) {
                    throw new ResponseStatusException(BAD_GATEWAY, "Invalid organization");
                }
                selectedId = selectedOrg.path("id").asText();
                if (!access.organizations().contains(selectedId)
                        || state.organizations.stream().noneMatch(o -> o.get("id").equals(selectedOrg.path("id").asText()))) {
                    throw new AccessDeniedException("I02 denied");
                }
            }
            // Existing audited pagination: 100 per page, max 500; overflow fails instead of truncating.
            List<Map<String, String>> currentOrgs = workspace.rows(state.dataset, "org", state.asOf).stream()
                    .map(o -> Map.of("id", o.get("ID").toString(), "name", o.get("NAME").toString())).toList();
            if (!access.equals(policy.require(state.dataset, "HR_PROFILE_READ", state.asOf, end))) {
                throw new AccessDeniedException("I02 scope changed");
            }
            if (!currentOrgs.equals(state.organizations)) {
                session.removeAttribute(SESSION);
                throw new ResponseStatusException(CONFLICT, "Candidates changed");
            }
            String requestedId = selectedId;
            var organizations = currentOrgs.stream()
                    .filter(o -> access.organizations().contains(o.get("id")))
                    .filter(o -> requestedId == null || requestedId.equals(o.get("id"))).toList();
            if (requestedId != null && organizations.size() != 1) {
                throw new AccessDeniedException("I02 denied");
            }
            remember(state,"",requestedId==null?"":requestedId,state.asOf,null,null);state.employeeChoices=List.of();
            finish(state, request.message(), session);
            return Map.of("status", "DEPT_LIST_RESULT", "revision", state.revision,
                    "dataset", state.dataset, "asOf", state.asOf, "organizations", organizations,
                    "organizationScope", requestedId == null ? "AUTHORIZED" : "SELECTED",
                    "includeDescendants", false, "complete", true);
        }

        if ("DEPT_SALARY_AVG".equals(value.path("intent").asText())) {
            if (!strings(value.get("operations")).equals(List.of("AVERAGE"))
                    || !strings(value.get("measures")).equals(List.of("ANNUAL_BASE"))
                    || !strings(value.get("missing_required")).isEmpty() || !value.get("organizations").isEmpty()
                    || value.hasNonNull("query_period") && !value.get("query_period").isEmpty()
                    || value.hasNonNull("employee_query") && !value.path("employee_query").asText().isEmpty())
                throw new ResponseStatusException(BAD_GATEWAY,"Invalid salary comparison interpretation");
            LocalDate salaryAt;
            try { salaryAt=LocalDate.parse(value.path("as_of").asText()); }
            catch(DateTimeException invalid){throw new ResponseStatusException(BAD_GATEWAY,"Invalid salary comparison date");}
            var hr=policy.require(state.dataset,"HR_PROFILE_READ",salaryAt,salaryAt.plusDays(1));
            var pay=policy.require(state.dataset,"COMPENSATION_READ",salaryAt,salaryAt.plusDays(1));
            var result=new LinkedHashMap<String,Object>(workspace.salaryComparison(state.dataset,salaryAt));
            if(!hr.equals(policy.require(state.dataset,"HR_PROFILE_READ",salaryAt,salaryAt.plusDays(1)))
                    || !pay.equals(policy.require(state.dataset,"COMPENSATION_READ",salaryAt,salaryAt.plusDays(1))))
                throw new AccessDeniedException("Salary scope changed");
            remember(state,"","",salaryAt,null,null);state.employeeChoices=List.of();
            finish(state,request.message(),session);
            result.put("status","DEPT_SALARY_RESULT");result.put("revision",state.revision);return result;
        }

        if ("DEPT_SALARY_RANK".equals(value.path("intent").asText())) {
            var operations=strings(value.get("operations"));
            if (!(operations.equals(List.of("MAX")) || operations.equals(List.of("MIN")))
                    || !strings(value.get("measures")).equals(List.of("ANNUAL_BASE"))
                    || !strings(value.get("missing_required")).isEmpty()
                    || !value.get("organizations").isEmpty()
                    || value.hasNonNull("query_period") || value.hasNonNull("employee_query"))
                throw new ResponseStatusException(BAD_GATEWAY,"Invalid salary rank interpretation");
            LocalDate salaryAt;
            try {salaryAt=LocalDate.parse(value.path("as_of").asText());}
            catch(DateTimeException invalid){throw new ResponseStatusException(BAD_GATEWAY,"Invalid salary rank date");}
            var hr=policy.require(state.dataset,"HR_PROFILE_READ",salaryAt,salaryAt.plusDays(1));
            var pay=policy.require(state.dataset,"COMPENSATION_READ",salaryAt,salaryAt.plusDays(1));
            var source=workspace.salaryComparison(state.dataset,salaryAt);
            if (!(source.get("organizations") instanceof List<?> rawRows)
                    || !Boolean.TRUE.equals(source.get("complete"))
                    || !state.dataset.equals(source.get("dataset"))
                    || !salaryAt.equals(source.get("asOf")))
                throw new ResponseStatusException(BAD_GATEWAY,"Invalid salary rank source");
            var authorized=new ArrayList<Map<String,Object>>();
            for (Object item:rawRows) {
                if (!(item instanceof Map<?,?> row) || !(row.get("id") instanceof String id)
                        || !hr.organizations().contains(id) || !pay.organizations().contains(id)
                        || !access.organizations().contains(id)
                        || state.organizations.stream().noneMatch(o->o.get("id").equals(id)))
                    throw new AccessDeniedException("Salary rank scope not fully authorized");
                var typed=new LinkedHashMap<String,Object>();
                for (var field:List.of("id","name","average")) typed.put(field,row.get(field));
                authorized.add(typed);
            }
            var operation=operations.equals(List.of("MAX"))
                    ?Emp3ChatbotAggregate.Operation.MAX:Emp3ChatbotAggregate.Operation.MIN;
            var ranked=Emp3ChatbotAggregate.salaryRows(authorized,operation,0,null,null,null);
            if (!hr.equals(policy.require(state.dataset,"HR_PROFILE_READ",salaryAt,salaryAt.plusDays(1)))
                    || !pay.equals(policy.require(state.dataset,"COMPENSATION_READ",salaryAt,salaryAt.plusDays(1)))
                    || !access.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.asOf,end)))
                throw new AccessDeniedException("Salary rank scope changed");
            remember(state,"","",salaryAt,null,null);state.employeeChoices=List.of();
            finish(state,request.message(),session);
            var response=new LinkedHashMap<String,Object>();
            response.put("status","DEPT_RANK_RESULT");response.put("revision",state.revision);
            response.put("dataset",state.dataset);response.put("asOf",salaryAt);
            response.put("organizations",ranked);response.put("metric","ANNUAL_BASE");
            response.put("operation",operations.getFirst());
            response.put("salaryBasis",source.get("salaryBasis"));response.put("currency","KRW");
            response.put("organizationScope","AUTHORIZED");response.put("includeDescendants",true);
            response.put("complete",true);response.put("synthetic",state.dataset.startsWith("SYN-"));
            return response;
        }

        if ("DEPT_HEADCOUNT_RANK".equals(value.path("intent").asText())) {
            var operations = strings(value.get("operations"));
            if (!(operations.equals(List.of("MAX")) || operations.equals(List.of("MIN")))
                    || !strings(value.get("measures")).equals(List.of("HEADCOUNT"))
                    || !strings(value.get("missing_required")).isEmpty()
                    || !value.get("organizations").isEmpty())
                throw new ResponseStatusException(BAD_GATEWAY,"Invalid headcount rank interpretation");
            LocalDate rankAt;
            try { rankAt=LocalDate.parse(value.path("as_of").asText()); }
            catch(DateTimeException invalid){throw new ResponseStatusException(BAD_GATEWAY,"Invalid headcount rank date");}
            var rankAccess=policy.require(state.dataset,"HR_PROFILE_READ",rankAt,rankAt.plusDays(1));
            var chart=workspace.chart(state.dataset,rankAt);
            if (!rankAt.equals(chart.get("asOf")) || !state.dataset.equals(chart.get("dataset"))
                    || !(chart.get("organizations") instanceof List<?> nodes))
                throw new ResponseStatusException(BAD_GATEWAY,"Invalid headcount rank chart");
            var authorized=new ArrayList<Map<String,Object>>();
            for (Object entry:nodes) {
                if (!(entry instanceof Map<?,?> node)) throw new ResponseStatusException(BAD_GATEWAY,"Invalid chart node");
                Object id=node.get("id");
                if (!rankAccess.organizations().contains(id) || !access.organizations().contains(id)
                        || state.organizations.stream().noneMatch(o->o.get("id").equals(id))
                        || !"DEPARTMENT".equals(node.get("subtitle"))) continue;
                if (!(id instanceof String) || !(node.get("label") instanceof String)
                        || !(node.get("headcount") instanceof Long || node.get("headcount") instanceof Integer))
                    throw new ResponseStatusException(BAD_GATEWAY,"Invalid headcount rank row");
                authorized.add(Map.of("id",id,"name",node.get("label"),"headcount",node.get("headcount")));
            }
            var operation=operations.equals(List.of("MAX"))
                    ?Emp3ChatbotAggregate.Operation.MAX:Emp3ChatbotAggregate.Operation.MIN;
            var ranked=Emp3ChatbotAggregate.headcountRows(authorized,operation,0);
            if (!rankAccess.equals(policy.require(state.dataset,"HR_PROFILE_READ",rankAt,rankAt.plusDays(1)))
                    || !access.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.asOf,end)))
                throw new AccessDeniedException("Department rank scope changed");
            remember(state,"","",rankAt,null,null);state.employeeChoices=List.of();
            finish(state,request.message(),session);
            var response=new LinkedHashMap<String,Object>();
            response.put("status","DEPT_RANK_RESULT");response.put("revision",state.revision);
            response.put("dataset",state.dataset);response.put("asOf",rankAt);
            response.put("organizations",ranked);response.put("metric","HEADCOUNT");
            response.put("operation",operations.getFirst());
            response.put("countBasis","허용 범위 내 부서별 직접 주 소속 재직자 수(하위 조직 제외)");
            response.put("organizationScope","AUTHORIZED");response.put("includeDescendants",false);
            response.put("complete",true);response.put("synthetic",state.dataset.startsWith("SYN-"));
            return response;
        }

        if ("DEPT_HEADCOUNT".equals(value.path("intent").asText())) {
            if (!strings(value.get("operations")).equals(List.of("COUNT"))
                    || !strings(value.get("measures")).equals(List.of("HEADCOUNT"))
                    || !strings(value.get("missing_required")).isEmpty()
                    || !value.get("organizations").isEmpty()) {
                throw new ResponseStatusException(BAD_GATEWAY, "Invalid department count interpretation");
            }
            LocalDate tableAt;
            try { tableAt = LocalDate.parse(value.path("as_of").asText()); }
            catch (DateTimeException invalid) { throw new ResponseStatusException(BAD_GATEWAY, "Invalid count date"); }
            var tableAccess = policy.require(state.dataset, "HR_PROFILE_READ", tableAt, tableAt.plusDays(1));
            var chart = workspace.chart(state.dataset, tableAt);
            if (!tableAt.equals(chart.get("asOf")) || !state.dataset.equals(chart.get("dataset"))
                    || !(chart.get("organizations") instanceof List<?> nodes)) {
                throw new ResponseStatusException(BAD_GATEWAY, "Invalid department count chart");
            }
            var rows = new ArrayList<Map<String,Object>>();
            for (Object entry : nodes) {
                if (!(entry instanceof Map<?,?> node)) throw new ResponseStatusException(BAD_GATEWAY, "Invalid chart node");
                Object id = node.get("id");
                if (!tableAccess.organizations().contains(id) || !access.organizations().contains(id)
                        || state.organizations.stream().noneMatch(o -> o.get("id").equals(id))
                        || !"DEPARTMENT".equals(node.get("subtitle"))) continue;
                Object count = node.get("headcount"), label = node.get("label");
                if (!(label instanceof String) || !(count instanceof Long || count instanceof Integer)
                        || ((Number)count).longValue() < 0) throw new ResponseStatusException(BAD_GATEWAY, "Invalid department count");
                rows.add(Map.of("id",id,"name",label,"headcount",((Number)count).longValue()));
            }
            if (!tableAccess.equals(policy.require(state.dataset,"HR_PROFILE_READ",tableAt,tableAt.plusDays(1)))
                    || !access.equals(policy.require(state.dataset,"HR_PROFILE_READ",state.asOf,end))) {
                throw new AccessDeniedException("Department count scope changed");
            }
            remember(state,"","",tableAt,null,null);state.employeeChoices=List.of();
            finish(state,request.message(),session);
            return Map.of("status","DEPT_COUNT_RESULT","revision",state.revision,"dataset",state.dataset,"asOf",tableAt,
                    "organizations",rows,"organizationScope","AUTHORIZED","includeDescendants",false,
                    "countBasis","현재 권한 범위의 부서별 재직자·직접 주 소속 인원(중복 제외). 하위 조직 및 전체 회사 인원 합계가 아닙니다.",
                    "synthetic",state.dataset.startsWith("SYN-"),"complete",true);
        }

        if (!"EMP_COUNT".equals(value.path("intent").asText())
                || !strings(value.get("operations")).equals(List.of("COUNT"))
                || !strings(value.get("measures")).equals(List.of("HEADCOUNT"))
                || !value.path("as_of").asText().matches("\\d{4}-\\d{2}-\\d{2}")
                || value.get("organizations").size() != 1) {
            finish(state, request.message(), session);
            return Map.of(
                    "status", "UNSUPPORTED",
                    "revision", state.revision
            );
        }

        var org = value.get("organizations").get(0);

        if (!org.path("dataset").isString()
                || !org.path("id").isString()
                || !state.dataset.equals(org.path("dataset").asText())
                || org.size() != 2) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid organization"
            );
        }

        String orgId = org.path("id").asText();

        if (state.organizations.stream()
                .noneMatch(o -> o.get("id").equals(orgId))
                || !access.organizations().contains(orgId)) {
            throw new AccessDeniedException("I01 denied");
        }

        LocalDate countAt;
        try { countAt = LocalDate.parse(value.path("as_of").asText()); }
        catch (DateTimeException invalid) { throw new ResponseStatusException(BAD_GATEWAY, "Invalid count date"); }
        var countAccess = policy.require(state.dataset, "HR_PROFILE_READ", countAt, countAt.plusDays(1));
        if (!countAccess.organizations().contains(orgId)) throw new AccessDeniedException("I01 date scope denied");

        var chart = workspace.chart(state.dataset, countAt);
        var nodes = (List<Map<String, Object>>) chart.get("organizations");

        var selected = nodes.stream()
                .filter(o -> orgId.equals(o.get("id")))
                .toList();

        if (selected.size() != 1
                || !countAt.equals(chart.get("asOf"))) {
            throw new ResponseStatusException(BAD_GATEWAY, "Invalid chart");
        }

        var node = selected.getFirst();
        Object headcount = node.get("headcount");

        if (!(headcount instanceof Number number)
                || number.longValue() < 0) {
            throw new ResponseStatusException(BAD_GATEWAY, "Invalid count");
        }

        // Chart/list audited every page.
        // Audit failure throws before any count response.
        if (!countAccess.equals(policy.require(
                state.dataset,
                "HR_PROFILE_READ",
                countAt,
                countAt.plusDays(1)
        ))) {
            throw new AccessDeniedException("I01 scope changed");
        }

        remember(state,"",orgId,countAt,null,null);state.employeeChoices=List.of();
        finish(state, request.message(), session);

        return Map.of(
                "status", "COUNT_RESULT",
                "revision", state.revision,
                "organization", node.get("label"),
                "asOf", countAt,
                "headcount", headcount,
                "countBasis", "허용 범위 내 기준일 재직자·직접 주 소속 인원(중복 제외)",
                "synthetic", state.dataset.startsWith("SYN-")
        );
    }

    static void remember(State state,String employee,String org,LocalDate at,LocalDate from,LocalDate to){
        state.lastEmployee=employee;state.lastOrg=org;state.lastAt=at;state.lastStart=from==null?at.withDayOfYear(1):from;state.lastEnd=to==null?at.plusDays(1):to;
    }
    Map<String,Object> employeeResult(State state,HttpSession session,String message,String employee,String org,LocalDate at,LocalDate from,LocalDate to,String intent,Emp3Policy.Scope scope){
        Map<String,Object> result;
        if(intent.equals("EMP_TREND"))result=employeeReports.analysis(state.dataset,at,employee,org,from==null?at.withDayOfYear(1):from,to==null?at.plusDays(1):to,true);
        else result=from==null?employeeReports.report(state.dataset,at,employee):employeeReports.reportWindow(state.dataset,at,employee,from,to);
        if(!scope.equals(service.policy().require(state.dataset,"HR_PROFILE_READ",at,at.plusDays(1))))throw new AccessDeniedException("Employee scope changed");
        if(org.isEmpty()&&result.get("employee") instanceof Map<?,?> profile&&profile.get("orgId") instanceof String id)org=id;
        remember(state,employee,org,at,from,to);state.employeeChoices=List.of();state.employeeQuestions=0;state.employeeInterpretationBudget=0;finish(state,message,session);
        return Map.of("status",intent.equals("EMP_TREND")?"EMP3_ANALYSIS_RESULT":"EMPLOYEE_REPORT_RESULT","revision",state.revision,intent.equals("EMP_TREND")?"analysis":"report",result);
    }

    static void finish(
            State state,
            String message,
            HttpSession session
    ) {
        state.messages.add(message);
        state.revision++;
        session.setAttribute(SESSION, state);
    }

    static List<String> strings(JsonNode node) {
        if (node == null || !node.isArray()) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid interpretation"
            );
        }

        var result = new ArrayList<String>();

        for (var item : node) {
            if (!item.isString()) {
                throw new ResponseStatusException(
                        BAD_GATEWAY, "Invalid interpretation"
                );
            }
            result.add(item.asText());
        }

        return result;
    }

    static void validate(JsonNode value, String id, State state) {
        Set<String> fields = Set.of(
                "apiVersion", "requestId", "dataset", "candidateVersion",
                "status", "intent", "operations", "as_of", "measures",
                "message", "organizations", "missing_required",
                "budget_used", "max_clarifications", "gate_allowed"
        );

        boolean lookup=value!=null&&Set.of("EMP_REPORT","EMP_LIST","EMP_TREND","DEPT_STATS","DEPT_PERFORMANCE").contains(value.path("intent").asText());
        if (value == null
                || !value.isObject()
                || ("ANALYSIS_READY".equals(value.path("status").asText())
                    && (!value.path("intent").isString() || value.path("intent").asText().isBlank()))
                || value.size() != fields.size() + (lookup?1:0) + (lookup&&value.has("query_period")?1:0)
                || (lookup&&(!value.path("employee_query").isString()||value.path("employee_query").asText().length()>200))
                || (lookup&&value.has("query_period")&&(!value.path("query_period").isArray()||value.path("query_period").size()!=2||!value.path("query_period").get(0).isString()||!value.path("query_period").get(1).isString()))
                || !fields.stream().allMatch(value::has)
                || !value.path("apiVersion").isIntegralNumber()
                || value.path("apiVersion").asInt() != 1
                || !id.equals(value.path("requestId").asText())
                || !state.dataset.equals(value.path("dataset").asText())
                || !state.version.equals(value.path("candidateVersion").asText())
                || !value.path("gate_allowed").isBoolean()
                || value.path("gate_allowed").asBoolean()
                || !value.path("budget_used").isIntegralNumber()
                || value.path("budget_used").bigIntegerValue().signum() < 0
                || value.path("budget_used").bigIntegerValue()
                .compareTo(java.math.BigInteger.valueOf(3)) > 0
                || !value.path("max_clarifications").isIntegralNumber()
                || value.path("max_clarifications").asInt() != 3
                || !value.path("message").isString()
                || value.path("message").asText().length() > 2000
                || !value.path("organizations").isArray()
                || !Set.of(
                "ANALYSIS_READY",
                "CLARIFICATION_REQUIRED",
                "ENTITY_CONFIRMATION_REQUIRED",
                "ASK_SWITCH_CONFIRMATION",
                "RESUME_PREVIOUS",
                "CLARIFICATION_LIMIT",
                "TARGET_UNRESOLVED",
                "UNSUPPORTED",
                "IN_DOMAIN_UNSUPPORTED",
                "OUT_OF_SCOPE",
                "CANCELLED",
                "WELCOME"
        ).contains(value.path("status").asText())) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid interpretation"
            );
        }

        strings(value.get("operations"));
        strings(value.get("measures"));
        strings(value.get("missing_required"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<?> denied() {
        return ResponseEntity.status(403)
                .body(Map.of("code", "I01_DENIED"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> rejected(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("code", "I01_REJECTED"));
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            DateTimeException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest()
                .body(Map.of("code", "I01_INVALID_INPUT"));
    }

    @ExceptionHandler(jin.boot.erp.security.ChatbotUsePolicy.Invalidated.class)
    ResponseEntity<?> usageChanged(jin.boot.erp.security.ChatbotUsePolicy.Invalidated error) {
        return ResponseEntity.status(error.getStatusCode()).cacheControl(org.springframework.http.CacheControl.noStore())
                .body(Map.of("code","CHATBOT_ACCESS_INVALIDATED"));
    }
    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<?> database() {
        return ResponseEntity.status(503)
                .body(Map.of("code", "I01_UNAVAILABLE"));
    }
}
