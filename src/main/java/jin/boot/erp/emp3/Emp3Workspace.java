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
