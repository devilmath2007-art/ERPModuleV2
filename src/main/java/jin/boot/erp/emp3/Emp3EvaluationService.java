package jin.boot.erp.emp3;

import java.math.*;
import java.time.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.springframework.http.HttpStatus.*;

@Service
public class Emp3EvaluationService {
    final Emp3Service service;final ObjectMapper json;
    public Emp3EvaluationService(Emp3Service service,ObjectMapper json){this.service=service;this.json=json;}
    String encode(Object object){return json.writeValueAsString(object);}
    Object canonical(tools.jackson.databind.JsonNode node){if(node.isObject()){var sorted=new TreeMap<String,Object>();node.properties().forEach(e->sorted.put(e.getKey(),canonical(e.getValue())));return sorted;}if(node.isArray()){var list=new ArrayList<Object>();node.forEach(n->list.add(canonical(n)));return list;}if(node.isNull())return null;if(node.isNumber())return node.decimalValue();if(node.isBoolean())return node.asBoolean();return node.asText();}
    String hash(Object object){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encode(canonical(json.valueToTree(object))).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA256 unavailable");}}
    void companyScope(String dataset,Emp3Policy.Scope scope){var roots=service.database().queryForList("SELECT ID FROM E3_ORG WHERE DATASET_ID=? AND KIND='COMPANY'",String.class,dataset);if(roots.stream().noneMatch(scope.organizations()::contains))throw new AccessDeniedException("Company-scoped model capability required");}
    static BigDecimal n(Map<String,Object> row,String key){Object v=row.get(key);return v==null?null:new BigDecimal(v.toString());}
    record Context(Map<String,Object> appraisal,LocalDate start,LocalDate end,List<Emp3Calculator.Item> items) {}
    Context context(String dataset,String appraisal,String capability){return context(dataset,appraisal,capability,null);}
    Context context(String dataset,String appraisal,String capability,String model){
        service.policy().require(dataset,capability,LocalDate.now(),LocalDate.now().plusDays(1));
        // Resolve dates only after a current, bounded capability check using the dataset's period.
        var dates=service.database().queryForList("SELECT P.START_ON,P.END_ON FROM E3_APPRAISAL A JOIN E3_PERIOD P ON P.DATASET_ID=A.DATASET_ID AND P.ID=A.PERIOD_ID WHERE A.DATASET_ID=? AND A.ID=?",Emp3Service.id(dataset),Emp3Service.id(appraisal));
        if(dates.size()!=1)throw new ResponseStatusException(NOT_FOUND,"EMP3 record unavailable");LocalDate start=Emp3Integrity.date(dates.getFirst().get("START_ON")),end=Emp3Integrity.date(dates.getFirst().get("END_ON"));
        var app=service.requiredRow(dataset,"appraisal",appraisal,capability,start,end);
        List<Map<String,Object>> rows=service.database().queryForList("SELECT M.CODE,M.CALC_TYPE,M.SENSITIVITY,O.STATE,O.ACTUAL,O.TARGET,O.PREVIOUS_VALUE,I.WEIGHT,I.MISSING_POLICY,I.DEFAULT_SCORE,I.SMOOTHING_C,I.SCORE_FLOOR,I.SCORE_CAP FROM E3_MODEL_ITEM I JOIN E3_METRIC M ON M.DATASET_ID=I.DATASET_ID AND M.ID=I.METRIC_ID LEFT JOIN E3_APPRAISAL_ITEM AI ON AI.DATASET_ID=I.DATASET_ID AND AI.APPRAISAL_ID=? AND AI.METRIC_ID=I.METRIC_ID LEFT JOIN E3_OBSERVATION O ON O.DATASET_ID=AI.DATASET_ID AND O.ID=AI.OBSERVATION_ID WHERE I.DATASET_ID=? AND I.MODEL_ID=? ORDER BY M.CODE",appraisal,dataset,app.get("MODEL_ID"));
        if(model!=null){service.requiredRow(dataset,"employee",app.get("EMPLOYEE_ID").toString(),"APPRAISAL_READ",start,end);service.requiredRow(dataset,"model",model,"HR_PROFILE_READ",start,end);rows=service.database().queryForList("SELECT M.CODE,M.CALC_TYPE,M.SENSITIVITY,O.STATE,O.ACTUAL,O.TARGET,O.PREVIOUS_VALUE,I.WEIGHT,I.MISSING_POLICY,I.DEFAULT_SCORE,I.SMOOTHING_C,I.SCORE_FLOOR,I.SCORE_CAP FROM E3_MODEL_ITEM I JOIN E3_METRIC M ON M.DATASET_ID=I.DATASET_ID AND M.ID=I.METRIC_ID LEFT JOIN E3_OBSERVATION O ON O.DATASET_ID=I.DATASET_ID AND O.METRIC_ID=I.METRIC_ID AND O.EMPLOYEE_ID=? AND O.PERIOD_ID=? WHERE I.DATASET_ID=? AND I.MODEL_ID=? ORDER BY M.CODE",app.get("EMPLOYEE_ID"),app.get("PERIOD_ID"),dataset,model);app=new LinkedHashMap<>(app);app.put("MODEL_ID",model);}
        if(rows.size()>1000)throw new IllegalArgumentException("Model item limit");
        var items=new ArrayList<Emp3Calculator.Item>();
        for(var r:rows){if("ECONOMIC".equals(r.get("CALC_TYPE"))||Set.of("COMPENSATION","LABOR_COST").contains(r.get("SENSITIVITY"))){service.requiredRow(dataset,"employee",app.get("EMPLOYEE_ID").toString(),"LABOR_COST_READ",start,end);service.requiredRow(dataset,"employee",app.get("EMPLOYEE_ID").toString(),"COMPENSATION_READ",start,end);}
            // Legacy research source cap150 remains untouched. Model items of newly managed versions carry explicit limits;
            // original generator versions are evaluated with the approved research settings override.
            boolean original=Set.of("WORKER","MANAGER","SPECIALIST","SALES","PRODUCTION","RD","EXECUTIVE","ECONOMIC").contains(app.get("MODEL_ID"));
            items.add(new Emp3Calculator.Item((String)r.get("CODE"),(String)r.get("CALC_TYPE"),r.get("STATE")==null?"MISSING":(String)r.get("STATE"),n(r,"ACTUAL"),n(r,"TARGET"),n(r,"PREVIOUS_VALUE"),n(r,"WEIGHT"),(String)r.get("MISSING_POLICY"),n(r,"DEFAULT_SCORE"),n(r,"SMOOTHING_C"),original?null:n(r,"SCORE_FLOOR"),original?null:n(r,"SCORE_CAP")));
        }return new Context(app,start,end,items);
    }
    public Map<String,Object> preview(String dataset,String appraisal){return previewModel(dataset,appraisal,null);}
    public Map<String,Object> previewModel(String dataset,String appraisal,String model){
        var c=context(dataset,appraisal,"APPRAISAL_READ",model);var config=service.configuration().current();var result=Emp3Calculator.aggregate(c.items,config);
        var out=new LinkedHashMap<String,Object>();out.put("appraisal",appraisal);out.put("evaluationState","TEMPORARY");out.put("workflowState",c.appraisal.get("STATUS"));out.put("calculation",result);out.put("settings",config);out.put("inputHash",hash(c.items));out.put("configHash",hash(Map.of("settings",config,"items",c.items)));out.put("metricDefinitions",service.database().queryForList("SELECT M.CODE,M.NAME,M.UNIT,M.CALC_TYPE FROM E3_METRIC M JOIN E3_MODEL_ITEM I ON I.DATASET_ID=M.DATASET_ID AND I.METRIC_ID=M.ID WHERE I.DATASET_ID=? AND I.MODEL_ID=? ORDER BY M.CODE",dataset,c.appraisal.get("MODEL_ID")));out.put("inputs",c.items);out.put("modelDefinition",service.database().queryForMap("SELECT ID,CODE,VERSION,STATUS FROM E3_MODEL WHERE DATASET_ID=? AND ID=?",dataset,c.appraisal.get("MODEL_ID")));out.put("periodStart",c.start);out.put("periodEnd",c.end);out.put("model",c.appraisal.get("MODEL_ID"));out.put("researchOnly",true);out.put("warning","Provisional score does not satisfy finalization; missingness is not random by assumption");context(dataset,appraisal,"APPRAISAL_READ",model);service.auditor().read(service.policy().require(dataset,"APPRAISAL_READ",c.start,c.end).actor(),1);return out;
    }
    public record Save(long expectedVersion) {}
    public Map<String,Object> economics(String dataset,String employee,LocalDate start,LocalDate end){
        Emp3Service.window(start,end);if(start.getDayOfMonth()!=1||end.getDayOfMonth()!=1)throw new IllegalArgumentException("Economic period must cover complete calendar months");for(String cap:List.of("APPRAISAL_READ","COMPENSATION_READ","LABOR_COST_READ"))service.requiredRow(dataset,"employee",employee,cap,start,end);
        var costs=service.database().queryForList("SELECT C.SALARY_ACCRUAL,C.TOTAL_COST,C.STATE,C.CURRENCY FROM E3_LABOR_COST C JOIN E3_PERIOD P ON P.DATASET_ID=C.DATASET_ID AND P.ID=C.PERIOD_ID WHERE C.DATASET_ID=? AND C.EMPLOYEE_ID=? AND P.START_ON>=? AND P.END_ON<=?",dataset,employee,java.sql.Date.valueOf(start),java.sql.Date.valueOf(end));
        long expectedMonths=java.time.temporal.ChronoUnit.MONTHS.between(start,end);boolean complete=costs.size()==expectedMonths;BigDecimal salary=BigDecimal.ZERO,cost=BigDecimal.ZERO;var currencies=new HashSet<String>();
        for(var c:costs){currencies.add((String)c.get("CURRENCY"));if(c.get("TOTAL_COST")==null||c.get("SALARY_ACCRUAL")==null)complete=false;else{cost=cost.add(n(c,"TOTAL_COST"));salary=salary.add(n(c,"SALARY_ACCRUAL"));}}
        var outcomes=service.database().queryForList("SELECT DISTINCT O.ID,O.VALUE_AMOUNT,O.CURRENCY,O.VALUE_BASIS FROM E3_OUTCOME O JOIN E3_CONTRIBUTION C ON C.DATASET_ID=O.DATASET_ID AND C.OUTCOME_ID=O.ID JOIN E3_PERIOD P ON P.DATASET_ID=O.DATASET_ID AND P.ID=O.PERIOD_ID WHERE O.DATASET_ID=? AND C.EMPLOYEE_ID=? AND O.STATUS='APPROVED' AND P.START_ON>=? AND P.END_ON<=?",dataset,employee,java.sql.Date.valueOf(start),java.sql.Date.valueOf(end));
        if(outcomes.size()>1000)throw new IllegalArgumentException("Economic source limit");var parts=new TreeMap<String,BigDecimal>();for(String kind:List.of("DIRECT","INDIRECT","STRATEGIC"))parts.put(kind,BigDecimal.ZERO);var bases=new HashSet<String>();
        for(var o:outcomes){currencies.add((String)o.get("CURRENCY"));bases.add((String)o.get("VALUE_BASIS"));var source=service.database().queryForList("SELECT ID,EMPLOYEE_ID,KIND,\"SHARE\" FROM E3_CONTRIBUTION WHERE DATASET_ID=? AND OUTCOME_ID=? ORDER BY ID",dataset,o.get("ID"));var shares=source.stream().map(c->new Emp3Contribution.Share((String)c.get("ID"),(String)c.get("EMPLOYEE_ID"),(String)c.get("KIND"),n(c,"SHARE"))).toList();var allocated=Emp3Contribution.apportion((String)o.get("ID"),n(o,"VALUE_AMOUNT"),shares);
            for(var s:shares)if(s.employee().equals(employee))parts.put(s.kind(),parts.get(s.kind()).add(allocated.get(s.id())));
        }
        if(currencies.size()>1||bases.size()>1)throw new IllegalArgumentException("Mixed currency/value basis cannot aggregate");
        BigDecimal value=parts.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add);String basis=bases.isEmpty()?"BEFORE_LABOR":bases.iterator().next();var output=new LinkedHashMap<String,Object>();output.put("employee",employee);output.put("start",start);output.put("end",end);output.put("currency",currencies.isEmpty()?"UNKNOWN":currencies.iterator().next());var visibleParts=new TreeMap<String,Object>();parts.forEach((k,v)->visibleParts.put(k,outcomes.isEmpty()?null:v));output.put("contributions",visibleParts);output.put("attributedValue",outcomes.isEmpty()?null:value);output.put("salaryAccrual",complete?salary:null);output.put("totalCost",complete?cost:null);output.put("approvedSourceCount",outcomes.size());output.put("contributionState",outcomes.isEmpty()?"NO_APPROVED_SOURCE":value.signum()==0?"APPROVED_ZERO":"APPROVED");output.put("costComplete",complete);if(outcomes.isEmpty()){var unknown=new LinkedHashMap<String,Object>();unknown.put("salaryEfficiency",null);unknown.put("costEfficiency",null);unknown.put("netValue",null);unknown.put("basis","NO_APPROVED_SOURCE");output.put("economics",unknown);}else output.put("economics",Emp3Calculator.economic(value,complete?salary:null,complete?cost:null,basis));output.put("researchOnly",true);for(String capability:List.of("APPRAISAL_READ","COMPENSATION_READ","LABOR_COST_READ"))service.requiredRow(dataset,"employee",employee,capability,start,end);service.auditor().read(service.policy().require(dataset,"LABOR_COST_READ",start,end).actor(),1);return output;
    }
    @Transactional public Map<String,Object> calculate(String dataset,String appraisal,Save request){
        var c=context(dataset,appraisal,"APPRAISAL_WRITE");service.lock(dataset,request.expectedVersion);if(Set.of("FINALIZED","RELEASED","APPEAL").contains(c.appraisal.get("STATUS")))throw new ResponseStatusException(CONFLICT,"Final record immutable");
        var result=preview(dataset,appraisal);var calculation=(Emp3Calculator.Result)result.get("calculation");String run=UUID.randomUUID().toString(),id=UUID.randomUUID().toString();
        service.database().update("INSERT INTO E3_CALC_RUN(DATASET_ID,ID,CONFIG_HASH,INPUT_HASH,ALGORITHM,RUN_KIND,CREATED_AT) VALUES (?,?,?,?,?,'EXPERIMENT',?)",dataset,run,result.get("configHash"),result.get("inputHash"),"java-emp3-v1",OffsetDateTime.now());
        service.database().update("INSERT INTO E3_CALC_RESULT(DATASET_ID,ID,RUN_ID,APPRAISAL_ID,SCORE,ACTUAL_SHARE,DEFAULT_SHARE,ESTIMATED_SHARE,MISSING_SHARE,STATUS,TRACE_JSON) VALUES (?,?,?,?,?,?,?,?,?,?,?)",dataset,id,run,appraisal,calculation.score(),calculation.actualShare(),calculation.defaultShare(),calculation.estimatedShare(),calculation.missingShare(),calculation.status(),encode(result));
        service.advance(dataset);return Map.of("resultId",id,"version",request.expectedVersion+1,"evaluationState","TEMPORARY","calculation",calculation);
    }
    public record ModelItem(String metric,BigDecimal weight,String policy,BigDecimal defaultScore,BigDecimal smoothingC,BigDecimal floor,BigDecimal cap) {}
    public record Metric(long expectedVersion,String code,int version,String name,String unit,String calcType,String sensitivity) {}
    @Transactional public Map<String,Object> metric(String dataset,LocalDate start,LocalDate end,Metric request){
        companyScope(dataset,service.policy().require(dataset,"APPRAISAL_MODEL_WRITE",start,end));service.lock(dataset,request.expectedVersion);
        if(request.version<1||request.code==null||!request.code.matches("[A-Z0-9.]{1,12}")||request.name==null||request.name.isBlank()||request.name.length()>200||request.unit==null||request.unit.isBlank()||request.unit.length()>24||request.calcType==null||request.sensitivity==null||!Set.of("INCREASE","DECREASE","PROXIMITY","THRESHOLD","STEP","QUALITATIVE","ECONOMIC","GROWTH").contains(request.calcType)||!Set.of("APPRAISAL","HR_PROFILE","COMPENSATION","LABOR_COST").contains(request.sensitivity))throw new IllegalArgumentException("Metric definition");
        String id=UUID.randomUUID().toString();service.database().update("INSERT INTO E3_METRIC(DATASET_ID,ID,CODE,VERSION,NAME,UNIT,CALC_TYPE,SENSITIVITY) VALUES (?,?,?,?,?,?,?,?)",dataset,id,request.code,request.version,request.name,request.unit,request.calcType,request.sensitivity);service.advance(dataset);return Map.of("metricId",id,"version",request.expectedVersion+1);
    }
    public record Appraisal(long expectedVersion,String employee,String period,String model,String evaluator,int revision) {}
    @Transactional public Map<String,Object> appraisal(String dataset,Appraisal request){
        service.policy().require(dataset,"APPRAISAL_WRITE",LocalDate.now(),LocalDate.now().plusDays(1));
        var periods=service.database().queryForList("SELECT START_ON,END_ON FROM E3_PERIOD WHERE DATASET_ID=? AND ID=?",Emp3Service.id(dataset),Emp3Service.id(request.period));if(periods.size()!=1||request.revision<1)throw new IllegalArgumentException("Appraisal period/revision");
        LocalDate start=Emp3Integrity.date(periods.getFirst().get("START_ON")),end=Emp3Integrity.date(periods.getFirst().get("END_ON"));
        service.requiredRow(dataset,"employee",request.employee,"APPRAISAL_WRITE",start,end);if(request.evaluator!=null){if(request.evaluator.equals(request.employee))throw new IllegalArgumentException("No self evaluator");service.requiredRow(dataset,"employee",request.evaluator,"APPRAISAL_WRITE",start,end);}
        service.lock(dataset,request.expectedVersion);String app=UUID.randomUUID().toString();
        service.database().update("INSERT INTO E3_APPRAISAL(DATASET_ID,ID,EMPLOYEE_ID,PERIOD_ID,MODEL_ID,EVALUATOR_ID,STATUS,INPUT_HASH,REVISION) VALUES (?,?,?,?,?,?,'DRAFT',?,?)",dataset,app,request.employee,request.period,Emp3Service.id(request.model),request.evaluator,"0".repeat(64),request.revision);
        service.database().update("INSERT INTO E3_APPRAISAL_ITEM(DATASET_ID,ID,APPRAISAL_ID,METRIC_ID,OBSERVATION_ID) SELECT I.DATASET_ID,RAWTOHEX(SYS_GUID()),?,I.METRIC_ID,O.ID FROM E3_MODEL_ITEM I JOIN E3_OBSERVATION O ON O.DATASET_ID=I.DATASET_ID AND O.METRIC_ID=I.METRIC_ID AND O.EMPLOYEE_ID=? AND O.PERIOD_ID=? WHERE I.DATASET_ID=? AND I.MODEL_ID=?",app,request.employee,request.period,dataset,request.model);
        var c=context(dataset,app,"APPRAISAL_WRITE");if(c.items.isEmpty())throw new IllegalArgumentException("Empty model");service.database().update("UPDATE E3_APPRAISAL SET INPUT_HASH=? WHERE DATASET_ID=? AND ID=?",hash(c.items),dataset,app);service.advance(dataset);return Map.of("appraisalId",app,"version",request.expectedVersion+1,"evaluationState","TEMPORARY");
    }
    public record Contribution(String employee,String kind,BigDecimal share,String approver,String evidence) {}
    public record Shares(long expectedVersion,List<Contribution> items) {}
    @Transactional public Map<String,Object> contributions(String dataset,String outcome,LocalDate start,LocalDate end,Shares request){
        service.requiredRow(dataset,"outcome",outcome,"APPRAISAL_WRITE",start,end);service.lock(dataset,request.expectedVersion);
        if(request.items==null||request.items.isEmpty()||request.items.size()>1000)throw new IllegalArgumentException("Contribution limit");BigDecimal sum=BigDecimal.ZERO;var beneficiaries=new HashSet<String>();
        for(var c:request.items){service.requiredRow(dataset,"employee",c.employee,"APPRAISAL_WRITE",start,end);if(c.kind==null||!Set.of("DIRECT","INDIRECT","STRATEGIC").contains(c.kind)||Emp3Calculator.value(c.share).signum()<=0)throw new IllegalArgumentException("Contribution domain");sum=sum.add(c.share);beneficiaries.add(c.employee);}
        if(sum.compareTo(BigDecimal.ONE)!=0)throw new IllegalArgumentException("Shares must sum exactly one");
        for(var c:request.items){if(beneficiaries.contains(c.approver))throw new IllegalArgumentException("Independent approver required");service.requiredRow(dataset,"employee",c.approver,"APPRAISAL_WRITE",start,end);service.database().update("INSERT INTO E3_CONTRIBUTION(DATASET_ID,ID,OUTCOME_ID,EMPLOYEE_ID,KIND,\"SHARE\",APPROVER_ID,EVIDENCE_REF) VALUES (?,?,?,?,?,?,?,?)",dataset,UUID.randomUUID().toString(),outcome,c.employee,c.kind,c.share,c.approver,Emp3Service.id(c.evidence));}
        new Emp3Integrity(service.database()).validate(dataset);service.advance(dataset);return Map.of("version",request.expectedVersion+1,"state","DRAFT_ALLOCATION_REQUIRES_INDEPENDENT_APPROVAL");
    }
    public record Model(long expectedVersion,String code,int version,List<ModelItem> items) {}
    @Transactional public Map<String,Object> model(String dataset,LocalDate start,LocalDate end,Model request){
        var scope=service.policy().require(dataset,"APPRAISAL_MODEL_WRITE",start,end);companyScope(dataset,scope);service.lock(dataset,request.expectedVersion);
        if(request.version<1||request.items==null||request.items.isEmpty()||request.items.size()>1000||request.code==null||!request.code.matches("[A-Z0-9_]{1,24}"))throw new IllegalArgumentException("Model definition");
        BigDecimal sum=BigDecimal.ZERO;var metrics=new HashSet<String>();var cfg=service.configuration().current();for(var i:request.items){if(!metrics.add(Emp3Service.id(i.metric))||Emp3Calculator.value(i.weight).signum()<0||i.policy==null||!Set.of("DEFAULT","EXCLUDE","REQUIRED").contains(i.policy)||i.smoothingC==null||i.smoothingC.signum()<0||i.floor==null||i.cap==null||i.floor.compareTo(i.cap)>0||i.defaultScore==null||i.defaultScore.compareTo(i.floor)<0||i.defaultScore.compareTo(i.cap)>0)throw new IllegalArgumentException("Model item");
            var types=service.database().queryForList("SELECT CALC_TYPE FROM E3_METRIC WHERE DATASET_ID=? AND ID=?",dataset,i.metric);if(types.size()!=1||i.smoothingC.signum()>0&&!Set.of("INCREASE","DECREASE").contains(types.getFirst().get("CALC_TYPE")))throw new IllegalArgumentException("Metric/smoothing type");sum=sum.add(i.weight);}
        if(sum.signum()==0)throw new IllegalArgumentException("Positive model weight required");String model=UUID.randomUUID().toString();String config=hash(Map.of("items",request.items,"settings",cfg));
        service.database().update("INSERT INTO E3_MODEL(DATASET_ID,ID,CODE,VERSION,CONFIG_HASH,STATUS) VALUES (?,?,?,?,?,'DRAFT')",dataset,model,request.code,request.version,config);
        for(var i:request.items)service.database().update("INSERT INTO E3_MODEL_ITEM(DATASET_ID,ID,MODEL_ID,METRIC_ID,WEIGHT,MISSING_POLICY,DEFAULT_SCORE,SMOOTHING_C,SCORE_FLOOR,SCORE_CAP) VALUES (?,?,?,?,?,?,?,?,?,?)",dataset,UUID.randomUUID().toString(),model,i.metric,i.weight,i.policy,i.defaultScore,i.smoothingC,i.floor,i.cap);
        service.advance(dataset);return Map.of("modelId",model,"version",request.expectedVersion+1,"configHash",config);
    }
    public record Transition(long expectedVersion,String target,String resultId) {}
    @Transactional public Map<String,Object> approveOutcome(String dataset,String outcome,LocalDate start,LocalDate end,Save request){
        var row=service.requiredRow(dataset,"outcome",outcome,"APPRAISAL_CONTRIBUTION_APPROVE",start,end);var scope=service.policy().require(dataset,"APPRAISAL_CONTRIBUTION_APPROVE",start,end);service.lock(dataset,request.expectedVersion);
        if(!"DRAFT".equals(row.get("STATUS"))||scope.employee()==null)throw new AccessDeniedException("Independent mapped outcome approver required");
        var rows=service.database().queryForList("SELECT EMPLOYEE_ID,APPROVER_ID,\"SHARE\" FROM E3_CONTRIBUTION WHERE DATASET_ID=? AND OUTCOME_ID=?",dataset,outcome);BigDecimal sum=BigDecimal.ZERO;if(rows.isEmpty()||rows.size()>1000)throw new IllegalArgumentException("Outcome contribution limit");for(var r:rows){if(scope.employee().equals(r.get("EMPLOYEE_ID"))||!scope.employee().equals(r.get("APPROVER_ID")))throw new AccessDeniedException("Outcome approver separation");sum=sum.add(n(r,"SHARE"));}if(sum.compareTo(BigDecimal.ONE)!=0)throw new IllegalArgumentException("Shares must sum one");
        service.database().update("UPDATE E3_OUTCOME SET STATUS='APPROVED' WHERE DATASET_ID=? AND ID=?",dataset,outcome);new Emp3Integrity(service.database()).validate(dataset);service.advance(dataset);return Map.of("status","APPROVED","version",request.expectedVersion+1);
    }
    @Transactional public Map<String,Object> approveModel(String dataset,String model,LocalDate start,LocalDate end,Save request){
        var scope=service.policy().require(dataset,"APPRAISAL_MODEL_APPROVE",start,end);companyScope(dataset,scope);service.lock(dataset,request.expectedVersion);
        if(service.database().update("UPDATE E3_MODEL SET STATUS='APPROVED' WHERE DATASET_ID=? AND ID=? AND STATUS='DRAFT'",Emp3Service.id(dataset),Emp3Service.id(model))!=1)throw new ResponseStatusException(CONFLICT,"Model status conflict");service.advance(dataset);return Map.of("status","APPROVED","version",request.expectedVersion+1);
    }
    @Transactional public Map<String,Object> transition(String dataset,String appraisal,Transition request){
        var c=context(dataset,appraisal,"APPRAISAL_REVIEW");var scope=service.policy().require(dataset,"APPRAISAL_REVIEW",c.start,c.end);service.lock(dataset,request.expectedVersion);
        String from=(String)c.appraisal.get("STATUS"),target=request.target;
        if(target==null||!Set.of("REVIEW","FINALIZED","RELEASED").contains(target))throw new IllegalArgumentException("Transition target required");
        if(!(from.equals("DRAFT")&&target.equals("REVIEW")||from.equals("REVIEW")&&target.equals("FINALIZED")||from.equals("FINALIZED")&&target.equals("RELEASED")))throw new ResponseStatusException(CONFLICT,"Invalid transition");
        if(target.equals("FINALIZED")){
            if(scope.employee()==null||scope.employee().equals(c.appraisal.get("EMPLOYEE_ID"))||scope.employee().equals(c.appraisal.get("EVALUATOR_ID")))throw new AccessDeniedException("Independent mapped reviewer required");
            if(service.database().queryForObject("SELECT COUNT(*) FROM E3_MODEL WHERE DATASET_ID=? AND ID=? AND STATUS='APPROVED'",Integer.class,dataset,c.appraisal.get("MODEL_ID"))!=1)throw new ResponseStatusException(CONFLICT,"Approved model required");
            var results=service.database().query("SELECT R.STATUS,R.TRACE_JSON,C.INPUT_HASH,C.CONFIG_HASH FROM E3_CALC_RESULT R JOIN E3_CALC_RUN C ON C.DATASET_ID=R.DATASET_ID AND C.ID=R.RUN_ID WHERE R.DATASET_ID=? AND R.ID=? AND R.APPRAISAL_ID=?",(rs,n)->Map.of("STATUS",rs.getString(1),"TRACE_JSON",rs.getString(2),"INPUT_HASH",rs.getString(3),"CONFIG_HASH",rs.getString(4)),dataset,Emp3Service.id(request.resultId),appraisal);
            if(results.size()!=1||!"CALCULATED".equals(results.getFirst().get("STATUS")))throw new ResponseStatusException(CONFLICT,"Final-ready result required");
            var current=preview(dataset,appraisal);if(!current.get("inputHash").equals(results.getFirst().get("INPUT_HASH"))||!current.get("configHash").equals(results.getFirst().get("CONFIG_HASH")))throw new ResponseStatusException(CONFLICT,"Stale calculation");
            var parsed=json.readTree(results.getFirst().get("TRACE_JSON").toString());if(!parsed.path("calculation").path("status").asText().equals("CALCULATED"))throw new ResponseStatusException(CONFLICT,"Incomplete result");
            service.database().update("UPDATE E3_CALC_RUN SET RUN_KIND='OFFICIAL' WHERE DATASET_ID=? AND ID=(SELECT RUN_ID FROM E3_CALC_RESULT WHERE DATASET_ID=? AND ID=?)",dataset,dataset,request.resultId);
        }
        if(target.equals("RELEASED"))service.policy().require(dataset,"APPRAISAL_RELEASE",c.start,c.end);
        service.database().update("UPDATE E3_APPRAISAL SET STATUS=? WHERE DATASET_ID=? AND ID=? AND STATUS=?",target,dataset,appraisal,from);
        service.database().update("INSERT INTO E3_WORKFLOW_EVENT(DATASET_ID,ID,APPRAISAL_ID,ACTOR_ID,FROM_STATE,TO_STATE,OCCURRED_AT,REASON_CODE) VALUES (?,?,?,?,?,?,?,'RESEARCH_REVIEW')",dataset,UUID.randomUUID().toString(),appraisal,scope.employee(),from,target,OffsetDateTime.now());
        service.advance(dataset);return Map.of("workflowState",target,"evaluationState",target.equals("REVIEW")?"PENDING_FINAL":target,"version",request.expectedVersion+1);
    }
}
