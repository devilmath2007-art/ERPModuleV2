package jin.boot.erp.emp3;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

/** Read-only composition of existing, independently authorized EMP3 services. */
@Service
public class Emp3EmployeeReport {
 final Emp3Service service; final Emp3Workspace workspace; final Emp3Analysis analysis;
 final Emp3EvaluationService evaluations; final Emp3Insights insights;
 public Emp3EmployeeReport(Emp3Service s,Emp3Workspace w,Emp3Analysis a,Emp3EvaluationService e,Emp3Insights i){service=s;workspace=w;analysis=a;evaluations=e;insights=i;}
 @SuppressWarnings("unchecked") List<Map<String,Object>> all(String dataset,String resource,LocalDate start,LocalDate end,String employee){
  var rows=new ArrayList<Map<String,Object>>();String after="";
  do{var page=service.listEmployee(dataset,resource,start,end,after,100,employee);rows.addAll((List<Map<String,Object>>)page.get("rows"));if(rows.size()>1000)throw new IllegalArgumentException("Employee report source limit");after=(String)page.get("next");}while(!after.isEmpty());return rows;
 }
 @SuppressWarnings("unchecked") public List<Map<String,Object>> candidates(String dataset,LocalDate at,String org,String query){
  var chart=workspace.chart(dataset,at);var profiles=workspace.rows(dataset,"employee",at);
  var out=new ArrayList<Map<String,Object>>();
  for(var node:(List<Map<String,Object>>)chart.get("employees")){
   if(!org.isEmpty()&&!org.equals(node.get("orgId")))continue;
   var profile=profiles.stream().filter(p->p.get("ID").equals(node.get("id"))).findFirst().orElse(null);
   if(profile==null)continue;
   if(!query.isEmpty()&&!query.equals(profile.get("DISPLAY_NAME"))&&!query.equals(profile.get("EMPLOYEE_CODE"))&&!query.equals(profile.get("ID")))continue;
   var row=new LinkedHashMap<String,Object>();row.put("id",profile.get("ID"));row.put("name",profile.get("DISPLAY_NAME"));row.put("code",profile.get("EMPLOYEE_CODE"));row.put("organization",node.get("organization"));row.put("orgId",node.get("orgId"));row.put("grade",node.get("grade"));row.put("position",node.get("subtitle"));row.put("employmentState","재직");out.add(row);
  }
  return out;
 }
 boolean allowed(String dataset,String employee,String cap,LocalDate start,LocalDate end){
  if(!service.policy().has(dataset,cap,start,end))return false;
  try{service.requiredRow(dataset,"employee",employee,cap,start,end);return true;}
  catch(ResponseStatusException e){if(e.getStatusCode().value()==404)return false;throw e;}
 }
 public Map<String,Object> report(String dataset,LocalDate at,String employee){
  return reportWindow(dataset,at,employee,at.withDayOfYear(1),at.plusDays(1));
 }
 public Map<String,Object> reportWindow(String dataset,LocalDate at,String employee,LocalDate start,LocalDate end){
  Emp3Service.window(start,end);if(end.isAfter(at.plusDays(1)))throw new IllegalArgumentException("Report period exceeds reference date");
  var profileScope=service.policy().require(dataset,"HR_PROFILE_READ",at,at.plusDays(1));
  var sourceVersion=service.database().queryForObject("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?",Long.class,dataset);
  var cfg=service.configuration().current();
  var selected=candidates(dataset,at,"",employee);if(selected.size()!=1)throw new AccessDeniedException("Employee unavailable");
  var out=new LinkedHashMap<String,Object>();out.put("dataset",dataset);out.put("asOf",at.toString());out.put("employee",selected.getFirst());out.put("synthetic",dataset.startsWith("SYN-"));out.put("researchOnly",true);out.put("start",start.toString());out.put("end",end.toString());
  var permissions=new LinkedHashMap<String,Boolean>();
  var scopes=new LinkedHashMap<String,Emp3Policy.Scope>();
  boolean appraisal=allowed(dataset,employee,"APPRAISAL_READ",start,end);permissions.put("APPRAISAL_READ",appraisal);
  boolean compensation=allowed(dataset,employee,"COMPENSATION_READ",start,end);permissions.put("COMPENSATION_READ",compensation);
  boolean labor=allowed(dataset,employee,"LABOR_COST_READ",start,end);permissions.put("LABOR_COST_READ",labor);
  for(var permission:permissions.entrySet())if(permission.getValue())scopes.put(permission.getKey(),service.policy().require(dataset,permission.getKey(),start,end));
  out.put("compensation",compensation?all(dataset,"compensation",start,end,employee).stream().filter(r->employee.equals(r.get("EMPLOYEE_ID"))).toList():List.of());
  var previews=new ArrayList<Map<String,Object>>();var stored=new ArrayList<Map<String,Object>>();
  if(appraisal){
   var apps=all(dataset,"appraisal",start,end,employee).stream().filter(r->employee.equals(r.get("EMPLOYEE_ID"))).toList();
   var latest=new LinkedHashMap<String,Map<String,Object>>();
   for(var app:apps){String key=app.get("PERIOD_ID")+":"+app.get("MODEL_ID");var old=latest.get(key);if(old==null||new java.math.BigDecimal(app.get("REVISION").toString()).compareTo(new java.math.BigDecimal(old.get("REVISION").toString()))>0)latest.put(key,app);}
   // Existing preview enforces additional row permissions for financial model inputs.
   for(var app:latest.values()){
    try{evaluations.context(dataset,app.get("ID").toString(),"APPRAISAL_READ");}
    catch(AccessDeniedException denied){previews.add(Map.of("workflowState",app.get("STATUS"),"restricted",true));continue;}
    var preview=evaluations.preview(dataset,app.get("ID").toString());
    previews.add(preview);
   }
   out.put("observations",all(dataset,"observation",start,end,employee).stream().filter(r->employee.equals(r.get("EMPLOYEE_ID"))).toList());
   if(compensation&&labor){var ids=apps.stream().map(r->r.get("ID")).toList();stored.addAll(all(dataset,"calc_result",start,end,employee).stream().filter(r->ids.contains(r.get("APPRAISAL_ID"))).toList());}
  }else out.put("observations",List.of());
  out.put("evaluations",previews);out.put("storedEvaluations",stored);
  LocalDate economicEnd=end.getDayOfMonth()==1?end:end.withDayOfMonth(1);
  boolean economic=appraisal&&compensation&&labor&&start.getDayOfMonth()==1&&economicEnd.isAfter(start);
  if(economic)out.put("contribution",insights.contributionTrace(dataset,employee,start,economicEnd));
  else out.put("contribution",Map.of());
  out.put("permissions",permissions);out.put("economicAvailable",economic);
  for(var entry:permissions.entrySet())if(entry.getValue()!=allowed(dataset,employee,entry.getKey(),start,end))throw new AccessDeniedException("Report scope changed");
  for(var snapshot:scopes.entrySet())if(!snapshot.getValue().equals(service.policy().require(dataset,snapshot.getKey(),start,end)))throw new AccessDeniedException("Report scope changed");
  if(!profileScope.equals(service.policy().require(dataset,"HR_PROFILE_READ",at,at.plusDays(1))))throw new AccessDeniedException("Profile scope changed");
  if(!Objects.equals(sourceVersion,service.database().queryForObject("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?",Long.class,dataset))||!cfg.equals(service.configuration().current()))throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Report source changed");
  service.auditor().read(profileScope.actor(),1);return analysis.exact(out);
 }
 @SuppressWarnings("unchecked") public Map<String,Object> analysis(String dataset,LocalDate at,String employee,String organization,LocalDate start,LocalDate end,boolean trend){
  Emp3Service.window(start,end);if(end.isAfter(at.plusDays(1)))throw new IllegalArgumentException("Analysis period exceeds reference date");
  var profile=service.policy().require(dataset,"HR_PROFILE_READ",start,end);var appraisal=service.policy().require(dataset,"APPRAISAL_READ",start,end);
  if(!organization.isEmpty()&&(!profile.organizations().contains(organization)||!appraisal.organizations().contains(organization)))throw new AccessDeniedException("Organization scope denied");
  if(!employee.isEmpty())for(String cap:List.of("HR_PROFILE_READ","APPRAISAL_READ"))service.requiredRow(dataset,"employee",employee,cap,start,end);
  var source=service.database().queryForObject("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?",Long.class,dataset);var settings=service.configuration().current();
  var apps=employee.isEmpty()?analysis.all(dataset,"appraisal",start,end,1000):all(dataset,"appraisal",start,end,employee);
  var ids=new HashSet<Object>();apps.forEach(a->ids.add(a.get("PERIOD_ID")));
  var periods=analysis.all(dataset,"period",start,end,500).stream().filter(p->ids.contains(p.get("ID"))&&p.get("START_ON").toString().compareTo(start.toString())>=0&&p.get("END_ON").toString().compareTo(end.toString())<=0).sorted(Comparator.<Map<String,Object>,String>comparing(p->p.get("END_ON").toString()).thenComparing(p->p.get("START_ON").toString())).toList();
  var frames=new ArrayList<Map<String,Object>>();
  if(!periods.isEmpty()){
   String kind=periods.getLast().get("KIND").toString();var comparable=periods.stream().filter(p->kind.equals(p.get("KIND"))).toList();
   for(var period:comparable.subList(Math.max(0,comparable.size()-(trend?6:1)),comparable.size())){
    var report=analysis.report(dataset,period.get("ID").toString(),employee,"");
    var frame=new LinkedHashMap<String,Object>();for(String k:List.of("period","start","end","unit","basis"))frame.put(k,report.get(k));
    frame.put("rows",employee.isEmpty()?List.of():report.get("rows"));
    frame.put("groups",((List<Map<String,Object>>)report.get("groups")).stream().filter(g->organization.isEmpty()||organization.equals(g.get("organizationId"))).toList());frames.add(frame);
   }
  }
  if(!profile.equals(service.policy().require(dataset,"HR_PROFILE_READ",start,end))||!appraisal.equals(service.policy().require(dataset,"APPRAISAL_READ",start,end)))throw new AccessDeniedException("Analysis scope changed");
  if(!employee.isEmpty())for(String cap:List.of("HR_PROFILE_READ","APPRAISAL_READ"))service.requiredRow(dataset,"employee",employee,cap,start,end);
  if(!Objects.equals(source,service.database().queryForObject("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?",Long.class,dataset))||!settings.equals(service.configuration().current()))throw new ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT,"Analysis source changed");
  service.auditor().read(profile.actor(),frames.size());
  return analysis.exact(Map.of("dataset",dataset,"asOf",at.toString(),"start",start.toString(),"end",end.toString(),"employee",employee,"organization",organization,"frames",frames,"complete",true,"researchOnly",true,"selectionBasis","지정 범위의 최신 평가 기간. 추세는 동일 종류 최근 6기간까지. 부서 평균은 공식 평가가 아닌 연구 통계입니다."));
 }

}
