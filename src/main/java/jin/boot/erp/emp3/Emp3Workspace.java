package jin.boot.erp.emp3;
import java.time.*;import java.util.*;
import org.springframework.stereotype.Service;
/** UI and future read-only tools use the same scoped services, never another unrestricted query path. */
@Service
public class Emp3Workspace {
 final Emp3Service service;
 public Emp3Workspace(Emp3Service service){this.service=service;}
 @org.springframework.beans.factory.annotation.Autowired private Emp3Events events;
 public Map<String,Object> context(String dataset,LocalDate start,LocalDate end){
  Emp3Service.id(dataset);Emp3Service.window(start,end);var resources=new LinkedHashMap<String,Object>();var capabilities=new TreeSet<String>();
  var checked=new HashMap<String,Boolean>();
  for(var entry:Emp3Catalog.RESOURCES.entrySet()){var r=entry.getValue();String read=r.capability(),write=read.replace("_READ","_WRITE");boolean canRead=checked.computeIfAbsent(read,c->service.policy().has(dataset,c,start,end));boolean canWrite=checked.computeIfAbsent(write,c->service.policy().has(dataset,c,start,end));
   if(canRead||canWrite){var fields=new ArrayList<Map<String,Object>>();for(int i=0;i<r.columns().length;i++){String name=r.columns()[i];fields.add(Map.of("name",name,"type",r.types()[i],"required",!r.nullable().contains(name)));}resources.put(entry.getKey(),Map.of("read",canRead,"write",canWrite,"fields",fields,"inspect",service.canInspect(dataset,entry.getKey(),start,end)));if(canRead)capabilities.add(read);if(canWrite)capabilities.add(write);}
  }
  for(String c:List.of("APPRAISAL_MODEL_WRITE","APPRAISAL_MODEL_APPROVE","APPRAISAL_REVIEW","APPRAISAL_RELEASE","APPRAISAL_CONTRIBUTION_APPROVE"))if(service.policy().has(dataset,c,start,end))capabilities.add(c);
  if(resources.isEmpty())throw new org.springframework.security.access.AccessDeniedException("EMP3 access denied");
  boolean canChange=capabilities.stream().anyMatch(c->c.endsWith("_WRITE")||c.endsWith("_APPROVE")||c.endsWith("_REVIEW")||c.endsWith("_RELEASE"));Long version=canChange?service.database().queryForObject("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=?",Long.class,dataset):0L;
  var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();String accessRevision=events!=null&&auth!=null?events.watch(auth.getName(),dataset):null;
  LocalDate latestAsOf=service.database().queryForObject(
    "SELECT LATEST_AS_OF FROM E3_DATASET WHERE DATASET_ID=?",
    LocalDate.class,dataset);
   if(latestAsOf==null)throw new IllegalStateException("EMP3 latest reference date missing");
   return Map.of("dataset",dataset,"version",version,"resources",resources,"capabilities",capabilities,"researchOnly",true,"accessRevision",accessRevision==null?"":accessRevision,"latestAsOf",latestAsOf.toString());
 }
 List<Map<String,Object>> rows(String dataset,String resource,LocalDate at){
  var all=new ArrayList<Map<String,Object>>();String after="";do{var page=service.list(dataset,resource,at,at.plusDays(1),after,100);for(Object row:(List<?>)page.get("rows"))all.add((Map<String,Object>)row);after=(String)page.get("next");if(all.size()>500||all.size()==500&&!after.isEmpty())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"Chart scope exceeds500; narrow the organization");}while(!after.isEmpty());return all;
 }
 /** Point-in-time contract salary only; all source reads retain existing row filters and audits. */
 public Map<String,Object> salaryComparison(String dataset,LocalDate at){
  var end=at.plusDays(1);var hr=service.policy().require(dataset,"HR_PROFILE_READ",at,end);
  var pay=service.policy().require(dataset,"COMPENSATION_READ",at,end);
  var chart=chart(dataset,at);
  var organizations=(List<Map<String,Object>>)chart.get("organizations");
  var people=(List<Map<String,Object>>)chart.get("employees");
  var nodes=new LinkedHashMap<String,Map<String,Object>>();organizations.forEach(n->nodes.put((String)n.get("id"),n));
  var contracts=new HashMap<String,List<Map<String,Object>>>();
  for(var c:rows(dataset,"compensation",at))if("ANNUAL_BASE".equals(c.get("COMPONENT"))&&"ANNUAL".equals(c.get("FREQUENCY"))&&"KRW".equals(c.get("CURRENCY")))
   contracts.computeIfAbsent((String)c.get("EMPLOYEE_ID"),k->new ArrayList<>()).add(c);
  var sums=new HashMap<String,java.math.BigDecimal>();var included=new HashMap<String,Integer>();var excluded=new HashMap<String,Integer>();
  var departments=new LinkedHashSet<String>();
  for(var n:organizations)if("DEPARTMENT".equals(n.get("subtitle"))&&hr.organizations().contains(n.get("id"))&&pay.organizations().contains(n.get("id")))departments.add((String)n.get("id"));
  var seen=new HashSet<String>();int ungrouped=0;
  for(var person:people){
   String employee=(String)person.get("id"),direct=(String)person.get("orgId");
   if(!seen.add(employee))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"직원 주 소속이 중복되어 평균 연봉을 확정할 수 없습니다.");
   if(!(pay.organizations().contains(direct)||(pay.self()&&Objects.equals(employee,pay.employee()))))continue;
   // Existing employee-owned row policy (including SELF) is the final authority, not an org label.
   try{service.requiredRow(dataset,"employee",employee,"COMPENSATION_READ",at,end);}
   catch(org.springframework.web.server.ResponseStatusException denied){if(denied.getStatusCode().value()==404)continue;throw denied;}
   String department=direct;var visited=new HashSet<String>();
   while(department!=null&&nodes.containsKey(department)&&!"DEPARTMENT".equals(nodes.get(department).get("subtitle"))){
    if(!visited.add(department))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"조직 계층을 확정할 수 없습니다.");
    department=(String)nodes.get(department).get("parentId");
   }
   if(department==null||!nodes.containsKey(department)||!hr.organizations().contains(department)){ungrouped++;continue;}
   // SELF/team-only salary access authorizes this employee, never the parent's other staff.
   departments.add(department);
   var values=contracts.getOrDefault(employee,List.of());
   if(values.size()>1)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"기준일 유효 계약 기본연봉이 중복되어 평균을 확정할 수 없습니다.");
   if(values.isEmpty()||!"KNOWN".equals(values.getFirst().get("STATE"))||values.getFirst().get("AMOUNT")==null){excluded.merge(department,1,Integer::sum);continue;}
   var amount=new java.math.BigDecimal(values.getFirst().get("AMOUNT").toString());
   if(amount.signum()<=0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNPROCESSABLE_ENTITY,"계약 기본연봉 자료가 유효하지 않습니다.");
   sums.merge(department,amount,java.math.BigDecimal::add);included.merge(department,1,Integer::sum);
  }
  var result=new ArrayList<Map<String,Object>>();var total=java.math.BigDecimal.ZERO;int count=0,missing=0;
  for(String department:departments){int n=included.getOrDefault(department,0),m=excluded.getOrDefault(department,0);var sum=sums.getOrDefault(department,java.math.BigDecimal.ZERO);
   var row=new LinkedHashMap<String,Object>();row.put("id",department);row.put("name",nodes.get(department).get("label"));row.put("average",n==0?null:sum.divide(java.math.BigDecimal.valueOf(n),2,java.math.RoundingMode.HALF_UP).toPlainString());row.put("included",n);row.put("excluded",m);result.add(row);total=total.add(sum);count+=n;missing+=m;}
  if(!hr.equals(service.policy().require(dataset,"HR_PROFILE_READ",at,end))||!pay.equals(service.policy().require(dataset,"COMPENSATION_READ",at,end)))throw new org.springframework.security.access.AccessDeniedException("EMP3 salary scope changed");
  service.auditor().read(hr.actor(),result.size());
  var response=new LinkedHashMap<String,Object>();response.put("organizations",result);response.put("average",count==0?null:total.divide(java.math.BigDecimal.valueOf(count),2,java.math.RoundingMode.HALF_UP).toPlainString());response.put("included",count);response.put("excluded",missing);response.put("ungrouped",ungrouped);
  response.put("dataset",dataset);response.put("asOf",at);response.put("currency","KRW");response.put("organizationScope","AUTHORIZED");response.put("includeDescendants",true);response.put("complete",true);response.put("synthetic",dataset.startsWith("SYN-"));
  response.put("salaryBasis","기준일 유효 계약 기본연봉(ANNUAL_BASE/ANNUAL/KRW/KNOWN). 하위 팀은 가장 가까운 조회 가능한 부서에 한 번 귀속. 현재 인사·보수 권한 교집합의 평균이며 전사 평균을 보장하지 않습니다.");return response;
 }
 public Map<String,Object> chart(String dataset,LocalDate at){
  Emp3Service.id(dataset);var access=service.policy().require(dataset,"HR_PROFILE_READ",at,at.plusDays(1));
  var org=rows(dataset,"org",at);var parents=rows(dataset,"org_parent",at);var employee=rows(dataset,"employee",at);var employment=rows(dataset,"employment",at);var assignments=rows(dataset,"assignment",at);var reporting=rows(dataset,"reporting",at);
  var active=new HashSet<String>();employment.forEach(e->active.add((String)e.get("EMPLOYEE_ID")));employee.removeIf(e->!active.contains(e.get("ID")));
  var employeeIds=new HashSet<String>();employee.forEach(e->employeeIds.add((String)e.get("ID")));var orgNames=new HashMap<String,String>();org.forEach(o->orgNames.put((String)o.get("ID"),(String)o.get("NAME")));
  var assignment=new HashMap<String,Map<String,Object>>();assignments.forEach(a->assignment.put((String)a.get("EMPLOYEE_ID"),a));var parent=new HashMap<String,String>();parents.forEach(p->parent.put((String)p.get("CHILD_ID"),(String)p.get("PARENT_ID")));var manager=new HashMap<String,String>();reporting.forEach(r->{if(r.get("MANAGER_ID")!=null)manager.put((String)r.get("EMPLOYEE_ID"),(String)r.get("MANAGER_ID"));});
  var organizations=new ArrayList<Map<String,Object>>();for(var o:org){String id=(String)o.get("ID");long visible=assignment.values().stream().filter(a->id.equals(a.get("ORG_ID"))&&employeeIds.contains(a.get("EMPLOYEE_ID"))).count();var node=new LinkedHashMap<String,Object>();node.put("id",id);node.put("label",o.get("NAME"));node.put("subtitle",o.get("KIND"));node.put("parentId",orgNames.containsKey(parent.get(id))?parent.get(id):null);node.put("restrictedParent",parent.containsKey(id)&&!orgNames.containsKey(parent.get(id)));node.put("headcount",visible);organizations.add(node);}
  for(var node:organizations){var descendants=new HashSet<String>();descendants.add((String)node.get("id"));boolean changed;do{changed=false;for(var edge:parent.entrySet())if(orgNames.containsKey(edge.getKey())&&descendants.contains(edge.getValue()))changed|=descendants.add(edge.getKey());}while(changed);long total=assignment.values().stream().filter(a->descendants.contains(a.get("ORG_ID"))&&employeeIds.contains(a.get("EMPLOYEE_ID"))).map(a->a.get("EMPLOYEE_ID")).distinct().count();node.put("totalHeadcount",total);node.put("directFte",assignment.values().stream().filter(a->node.get("id").equals(a.get("ORG_ID"))&&employeeIds.contains(a.get("EMPLOYEE_ID"))).map(a->new java.math.BigDecimal(a.get("FTE").toString())).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add).toPlainString());node.put("totalFte",assignment.values().stream().filter(a->descendants.contains(a.get("ORG_ID"))&&employeeIds.contains(a.get("EMPLOYEE_ID"))).map(a->new java.math.BigDecimal(a.get("FTE").toString())).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add).toPlainString());}
  var people=new ArrayList<Map<String,Object>>();for(var e:employee){String id=(String)e.get("ID");var a=assignment.get(id);if(a==null)continue;var node=new LinkedHashMap<String,Object>();node.put("id",id);node.put("label",e.get("DISPLAY_NAME"));node.put("subtitle",a.get("POSITION")+" · "+a.get("TRACK"));node.put("parentId",employeeIds.contains(manager.get(id))?manager.get(id):null);node.put("restrictedParent",manager.containsKey(id)&&!employeeIds.contains(manager.get(id)));node.put("organization",orgNames.getOrDefault(a.get("ORG_ID"),"허용 범위 밖 조직"));node.put("orgId",orgNames.containsKey(a.get("ORG_ID"))?a.get("ORG_ID"):null);node.put("grade",a.get("GRADE"));node.put("fte",a.get("FTE"));people.add(node);}
  if(!access.equals(service.policy().require(dataset,"HR_PROFILE_READ",at,at.plusDays(1))))throw new org.springframework.security.access.AccessDeniedException("EMP3 scope changed");
  return Map.of("asOf",at,"dataset",dataset,"organizations",organizations,"employees",people,"countBasis","허용 범위 내 재직자·직접 소속, 중복 제외","maxNodes",500);
 }
}
