package jin.boot.erp.emp3;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Explicit allowlist, bound values, bounded pages, server-side row/field scope. No free SQL. */
@Service
public class Emp3Service {
    final JdbcTemplate db;final Emp3Policy policy;final Emp3Settings settings;final Emp3Audit audit;
    public Emp3Service(JdbcTemplate db,Emp3Policy policy,Emp3Settings settings,Emp3Audit audit){this.db=db;this.policy=policy;this.settings=settings;this.audit=audit;}
    public Emp3Audit auditor(){return audit;}
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.context.ApplicationEventPublisher events;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.beans.factory.ObjectProvider<jin.boot.erp.audit.AuditTrail> trails;
    public JdbcTemplate database(){return db;}
    public Emp3Policy policy(){return policy;}
    public Emp3Settings configuration(){return settings;}
    static String id(String s){if(s==null||!s.matches("[A-Za-z0-9_.:-]{1,64}"))throw new IllegalArgumentException("Identifier format");return s;}
    static void window(LocalDate start,LocalDate end){if(start==null||end==null||!end.isAfter(start)||end.isAfter(start.plusYears(10)))throw new IllegalArgumentException("Period must be [start,end), at most ten years");}
    record Filter(String sql,List<Object> args) {}
    Filter filter(String dataset,Emp3Catalog.Resource r,Emp3Policy.Scope scope,LocalDate start,LocalDate end){
        var args=new ArrayList<Object>();String owner=r.owner();String organizations=scope.organizations().isEmpty()?"NULL":String.join(",",Collections.nCopies(scope.organizations().size(),"?"));
        String employee=owner.equals("APPRAISAL_ID")?"(SELECT A.EMPLOYEE_ID FROM E3_APPRAISAL A WHERE A.DATASET_ID=T.DATASET_ID AND A.ID=T.APPRAISAL_ID)":owner.equals("EMPLOYEE_ID")?"T.EMPLOYEE_ID":r.table().equals("E3_EMPLOYEE")?"T.ID":null;
        if(employee!=null){String org="EXISTS (SELECT 1 FROM E3_ASSIGNMENT S WHERE S.DATASET_ID=T.DATASET_ID AND S.EMPLOYEE_ID="+employee+" AND NOT EXISTS (SELECT 1 FROM E3_ASSIGNMENT N WHERE N.DATASET_ID=S.DATASET_ID AND N.SUPERSEDES_ID=S.ID) AND S.ORG_ID IN ("+organizations+") AND S.VALID_FROM<=? AND (S.VALID_TO IS NULL OR S.VALID_TO>=?))";args.addAll(scope.organizations());args.add(java.sql.Date.valueOf(start));args.add(java.sql.Date.valueOf(end));
            if(scope.self()){String selfGuard=r.table().equals("E3_APPRAISAL")?" AND T.STATUS IN ('DRAFT','RELEASED')":Set.of("E3_CALC_RESULT","E3_APPRAISAL_ITEM").contains(r.table())?" AND EXISTS (SELECT 1 FROM E3_APPRAISAL SA WHERE SA.DATASET_ID=T.DATASET_ID AND SA.ID=T.APPRAISAL_ID AND SA.STATUS='RELEASED')":"";org+=" OR ("+employee+"=?"+selfGuard+")";args.add(scope.employee());}
            if(scope.assigned()&&Set.of("E3_APPRAISAL","E3_APPRAISAL_ITEM","E3_CALC_RESULT").contains(r.table())){org+=" OR EXISTS (SELECT 1 FROM E3_APPRAISAL AP WHERE AP.DATASET_ID=T.DATASET_ID AND AP.ID="+(r.table().equals("E3_APPRAISAL")?"T.ID":"T.APPRAISAL_ID")+" AND AP.EMPLOYEE_ID="+employee+" AND AP.EVALUATOR_ID=? AND EXISTS (SELECT 1 FROM E3_PERIOD P WHERE P.DATASET_ID=AP.DATASET_ID AND P.ID=AP.PERIOD_ID AND P.START_ON=? AND P.END_ON=?))";args.add(scope.employee());args.add(java.sql.Date.valueOf(start));args.add(java.sql.Date.valueOf(end));}
            return new Filter("("+org+")",args);
        }
        if(owner.equals("META")){return new Filter(scope.organizations().isEmpty()?"1=0":"1=1",args);}
        String orgColumn=owner.equals("ORG_SELF")?"T.ID":owner.equals("PROJECT_ID")?"(SELECT P.ORG_ID FROM E3_PROJECT P WHERE P.DATASET_ID=T.DATASET_ID AND P.ID=T.PROJECT_ID)":"T."+owner;
        args.addAll(scope.organizations());return new Filter(orgColumn+" IN ("+organizations+")",args);
    }
    static String columns(Emp3Catalog.Resource r){return Arrays.stream(r.columns()).map(c->"T."+Emp3Catalog.quoted(c)).collect(Collectors.joining(","));}
    Filter temporal(Emp3Catalog.Resource r,LocalDate start,LocalDate end){
        var args=new ArrayList<Object>();String sql="";
        if(List.of(r.columns()).contains("VALID_FROM")){sql+=" AND T.VALID_FROM<? AND (T.VALID_TO IS NULL OR T.VALID_TO>?)";args.add(java.sql.Date.valueOf(end));args.add(java.sql.Date.valueOf(start));}
        if(List.of(r.columns()).contains("SUPERSEDES_ID"))sql+=" AND NOT EXISTS (SELECT 1 FROM "+r.table()+" N WHERE N.DATASET_ID=T.DATASET_ID AND N.SUPERSEDES_ID=T.ID)";
        String period=List.of(r.columns()).contains("PERIOD_ID")?"T.PERIOD_ID":r.owner().equals("APPRAISAL_ID")?"(SELECT A.PERIOD_ID FROM E3_APPRAISAL A WHERE A.DATASET_ID=T.DATASET_ID AND A.ID=T.APPRAISAL_ID)":r.table().equals("E3_CONTRIBUTION")?"(SELECT O.PERIOD_ID FROM E3_OUTCOME O WHERE O.DATASET_ID=T.DATASET_ID AND O.ID=T.OUTCOME_ID)":null;
        if(period!=null){sql+=" AND EXISTS (SELECT 1 FROM E3_PERIOD P WHERE P.DATASET_ID=T.DATASET_ID AND P.ID="+period+" AND P.START_ON>=? AND P.END_ON<=?)";args.add(java.sql.Date.valueOf(start));args.add(java.sql.Date.valueOf(end));}return new Filter(sql,args);
    }
    public Map<String,Object> list(String dataset,String resource,LocalDate start,LocalDate end,String after,int limit){return listEmployee(dataset,resource,start,end,after,limit,"");}
    public Map<String,Object> listEmployee(String dataset,String resource,LocalDate start,LocalDate end,String after,int limit,String employee){
        id(dataset);window(start,end);if(limit<1||limit>100)throw new IllegalArgumentException("Page limit 1..100");if(after!=null&&!after.isEmpty())id(after);
        var r=Emp3Catalog.get(resource);var scope=policy.require(dataset,r.capability(),start,end);var f=filter(dataset,r,scope,start,end);
        var snapshots=new LinkedHashMap<String,Emp3Policy.Scope>();snapshots.put(r.capability(),scope);
        var args=new ArrayList<Object>();args.add(dataset);args.add(after==null?" ":after.isEmpty()?" ":after);args.addAll(f.args());
        var time=temporal(r,start,end);String temporal=time.sql();args.addAll(time.args());
        if(!employee.isEmpty()){
            id(employee);String column=r.owner().equals("EMPLOYEE_ID")?"T.EMPLOYEE_ID":r.owner().equals("APPRAISAL_ID")?"(SELECT A.EMPLOYEE_ID FROM E3_APPRAISAL A WHERE A.DATASET_ID=T.DATASET_ID AND A.ID=T.APPRAISAL_ID)":resource.equals("employee")?"T.ID":null;
            if(column==null)throw new IllegalArgumentException("Employee-owned resource required");temporal+=" AND "+column+"=?";args.add(employee);
        }
        if(resource.equals("observation"))temporal+=" AND EXISTS (SELECT 1 FROM E3_METRIC M WHERE M.DATASET_ID=T.DATASET_ID AND M.ID=T.METRIC_ID AND M.CALC_TYPE<>'ECONOMIC' AND M.SENSITIVITY NOT IN ('COMPENSATION','LABOR_COST'))";
        if(resource.equals("calc_result")){for(String extra:List.of("LABOR_COST_READ","COMPENSATION_READ")){var extraScope=policy.require(dataset,extra,start,end);snapshots.put(extra,extraScope);var extraFilter=filter(dataset,r,extraScope,start,end);temporal+=" AND "+extraFilter.sql();args.addAll(extraFilter.args());}}
        String calculationMeta=resource.equals("calc_result")?",(SELECT C.RUN_KIND FROM E3_CALC_RUN C WHERE C.DATASET_ID=T.DATASET_ID AND C.ID=T.RUN_ID) AS RUN_KIND,(SELECT A.STATUS FROM E3_APPRAISAL A WHERE A.DATASET_ID=T.DATASET_ID AND A.ID=T.APPRAISAL_ID) AS APPRAISAL_STATE":"";
        var rows=db.queryForList("SELECT "+columns(r)+calculationMeta+" FROM "+r.table()+" T WHERE T.DATASET_ID=? AND T.ID>? AND "+f.sql()+temporal+" ORDER BY T.ID FETCH FIRST "+(limit+1)+" ROWS ONLY",args.toArray());
        boolean more=rows.size()>limit;if(more)rows=new ArrayList<>(rows.subList(0,limit));
        // Oracle DATE is a business date, not an instant; Decimal must not pass through JS Number.
        for(var row:rows)for(int i=0;i<r.columns().length;i++){String name=r.columns()[i];Object value=row.get(name);if(value!=null){if(r.types()[i].equals("DATE"))row.put(name,Emp3Integrity.date(value).toString());else if(value instanceof BigDecimal number)row.put(name,number.toPlainString());}}
        // Never expose evaluator identity or evidence pointers through generic list/tool responses.
        for(var row:rows){row.remove("EVALUATOR_ID");row.remove("APPROVER_ID");row.remove("EVIDENCE_REF");row.remove("INPUT_HASH");row.remove("RATER_LEVEL");if(row.get("MANAGER_ID")!=null){try{requiredRow(dataset,"employee",row.get("MANAGER_ID").toString(),r.capability(),start,end);}catch(ResponseStatusException e){row.remove("MANAGER_ID");row.put("MANAGER_RESTRICTED",true);}}}
        if(resource.equals("calc_result"))for(var row:rows)row.put("EVALUATION_STATE","OFFICIAL".equals(row.get("RUN_KIND"))&&Set.of("FINALIZED","RELEASED").contains(row.get("APPRAISAL_STATE"))?"FINAL":"TEMPORARY");
        String next=more?(String)rows.getLast().get("ID"):"";
        // Recheck after the query and persist only a typed count before releasing any response.
        for(var snapshot:snapshots.entrySet())if(!snapshot.getValue().equals(policy.require(dataset,snapshot.getKey(),start,end)))throw new AccessDeniedException("EMP3 scope changed");
        audit.read(scope.actor(),rows.size());
        return Map.of("dataset",dataset,"synthetic",dataset.startsWith("SYN-"),"resource",resource,"start",start,"end",end,"rows",rows,"next",next,"researchOnly",true);
    }
    Map<String,Object> requiredRow(String dataset,String resource,String rowId,String capability,LocalDate start,LocalDate end){
        var r=Emp3Catalog.get(resource);var scope=policy.require(dataset,capability,start,end);var f=filter(dataset,r,scope,start,end);var args=new ArrayList<Object>();args.add(dataset);args.add(id(rowId));args.addAll(f.args());
        var time=temporal(r,start,end);args.addAll(time.args());var rows=db.queryForList("SELECT "+columns(r)+" FROM "+r.table()+" T WHERE T.DATASET_ID=? AND T.ID=? AND "+f.sql()+time.sql(),args.toArray());if(rows.size()!=1)throw new ResponseStatusException(NOT_FOUND,"EMP3 record unavailable");return rows.getFirst();
    }
    public boolean canInspect(String dataset,String resource,LocalDate start,LocalDate end){var r=Emp3Catalog.get(resource);if(!policy.has(dataset,r.capability(),start,end))return false;String write=Set.of("metric","model","model_item").contains(resource)?"APPRAISAL_MODEL_WRITE":r.capability().replace("_READ","_WRITE");return policy.has(dataset,write,start,end)||(r.capability().equals("APPRAISAL_READ")&&policy.has(dataset,"APPRAISAL_REVIEW",start,end));}
    boolean inspectRow(String dataset,String resource,String rowId,LocalDate start,LocalDate end){var r=Emp3Catalog.get(resource);var capabilities=new ArrayList<String>();capabilities.add(Set.of("metric","model","model_item").contains(resource)?"APPRAISAL_MODEL_WRITE":r.capability().replace("_READ","_WRITE"));if(r.capability().equals("APPRAISAL_READ"))capabilities.add("APPRAISAL_REVIEW");for(var cap:capabilities)if(policy.has(dataset,cap,start,end)){try{requiredRow(dataset,resource,rowId,cap,start,end);return true;}catch(ResponseStatusException e){if(e.getStatusCode().value()!=404)throw e;}}return false;}
    void protectDetail(String dataset,String resource,String rowId,Map<String,Object> row,LocalDate start,LocalDate end){if(resource.equals("calc_result"))for(String cap:List.of("LABOR_COST_READ","COMPENSATION_READ"))requiredRow(dataset,resource,rowId,cap,start,end);if(resource.equals("observation")){var metrics=db.queryForList("SELECT CALC_TYPE,SENSITIVITY FROM E3_METRIC WHERE DATASET_ID=? AND ID=?",dataset,row.get("METRIC_ID"));if(metrics.size()!=1)throw new AccessDeniedException("Metric unavailable");var metric=metrics.getFirst();if("ECONOMIC".equals(metric.get("CALC_TYPE"))||Set.of("COMPENSATION","LABOR_COST").contains(metric.get("SENSITIVITY")))for(String cap:List.of("LABOR_COST_READ","COMPENSATION_READ"))requiredRow(dataset,"employee",row.get("EMPLOYEE_ID").toString(),cap,start,end);}}
    public Map<String,Object> detail(String dataset,String resource,String rowId,LocalDate start,LocalDate end){id(dataset);window(start,end);if(!canInspect(dataset,resource,start,end)||!inspectRow(dataset,resource,rowId,start,end))throw new AccessDeniedException("Existing management row scope required");var r=Emp3Catalog.get(resource);var access=policy.require(dataset,r.capability(),start,end);var row=new LinkedHashMap<>(requiredRow(dataset,resource,rowId,r.capability(),start,end));protectDetail(dataset,resource,rowId,row,start,end);if(resource.equals("observation")){var links=db.queryForList("SELECT A.ID,A.MODEL_ID,M.VERSION AS MODEL_VERSION,M.CONFIG_HASH AS MODEL_SOURCE_CONFIG_HASH,A.STATUS FROM E3_APPRAISAL_ITEM I JOIN E3_APPRAISAL A ON A.DATASET_ID=I.DATASET_ID AND A.ID=I.APPRAISAL_ID JOIN E3_MODEL M ON M.DATASET_ID=A.DATASET_ID AND M.ID=A.MODEL_ID WHERE I.DATASET_ID=? AND I.OBSERVATION_ID=? ORDER BY A.ID FETCH FIRST 101 ROWS ONLY",dataset,rowId);if(links.size()>100)throw new IllegalArgumentException("Linked appraisal limit");var visible=new ArrayList<Map<String,Object>>();for(var link:links)try{requiredRow(dataset,"appraisal",link.get("ID").toString(),"APPRAISAL_READ",start,end);visible.add(link);}catch(ResponseStatusException e){if(e.getStatusCode().value()!=404)throw e;}row.put("LINKED_APPRAISALS",visible);}for(int i=0;i<r.columns().length;i++){String col=r.columns()[i];if(row.get(col)!=null&&r.types()[i].equals("DATE"))row.put(col,Emp3Integrity.date(row.get(col)).toString());}row.remove("EVALUATOR_ID");row.remove("APPROVER_ID");row.remove("RATER_LEVEL");row.remove("MANAGER_ID");if(!access.equals(policy.require(dataset,r.capability(),start,end))||!inspectRow(dataset,resource,rowId,start,end))throw new AccessDeniedException("EMP3 scope changed");protectDetail(dataset,resource,rowId,row,start,end);audit.read(access.actor(),1);return row;}
    public Map<String,Object> dictionary(String dataset,LocalDate start,LocalDate end){
        policy.require(dataset,"HR_PROFILE_READ",start,end);var resources=new LinkedHashMap<String,Object>();
        for(var e:Emp3Catalog.RESOURCES.entrySet()){var r=e.getValue();if(policy.has(dataset,r.capability(),start,end))resources.put(e.getKey(),Map.of("fields",Arrays.stream(r.columns()).filter(c->!Set.of("EVALUATOR_ID","APPROVER_ID","EVIDENCE_REF","INPUT_HASH","MANAGER_ID","RATER_LEVEL").contains(c)).toList(),"capability",r.capability(),"unitSource","METRIC.UNIT / CURRENCY / PERIOD", "maxRows",100));}
        return Map.of("version","emp3-query-v1","resources",resources,"rowScope","current account + current and historical grant + dataset + organization/employee + requested period", "joins","No names/free SQL; source mappings require explicit review", "externalTransmissionApproved",false);
    }
    void lock(String dataset,long expected){var rows=db.queryForList("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=? FOR UPDATE WAIT 5",id(dataset));if(rows.size()!=1||((Number)rows.getFirst().get("LOCK_VERSION")).longValue()!=expected)throw new ResponseStatusException(CONFLICT,"EMP3 revision conflict");}
    void advance(String dataset){db.update("UPDATE E3_DATASET SET LOCK_VERSION=LOCK_VERSION+1 WHERE DATASET_ID=?",dataset);if(events!=null)events.publishEvent(new Emp3Events.Changed(dataset,org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication()==null?null:org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName()));if(trails!=null&&trails.getIfAvailable()!=null)trails.getObject().success(jin.boot.erp.audit.AuditEntry.Domain.EMP3,jin.boot.erp.audit.AuditEntry.Action.UPDATE,null,1L);}
    public record Append(long expectedVersion,Map<String,Object> values,String parentId) {public Append{if(values==null||values.isEmpty()||values.size()>50)throw new IllegalArgumentException("Record fields required");values=Collections.unmodifiableMap(new LinkedHashMap<>(values));}}
    @Transactional public Map<String,Object> append(String dataset,String resource,LocalDate start,LocalDate end,Append request){
        window(start,end);var r=Emp3Catalog.get(resource);
        if(!Set.of("org","org_parent","job","employee","employment","assignment","reporting","responsibility","compensation","period","project","time_entry","labor_cost","outcome","observation","skill_record").contains(resource))throw new IllegalArgumentException("Use dedicated versioned model/contribution/appraisal operations");
        String capability=r.capability().replace("_READ","_WRITE");var scope=policy.require(dataset,capability,start,end);if(scope.organizations().isEmpty())throw new AccessDeniedException("ORG write scope required");lock(dataset,request.expectedVersion);
        var values=new LinkedHashMap<>(request.values);if(!List.of(r.columns()).containsAll(values.keySet()))throw new IllegalArgumentException("Unknown field");
        if(values.containsKey("VALID_FROM")&&(LocalDate.parse(values.get("VALID_FROM").toString()).isBefore(start)||values.get("VALID_TO")==null||LocalDate.parse(values.get("VALID_TO").toString()).isAfter(end)))throw new IllegalArgumentException("Write interval must be within authorized request interval");
        if(resource.equals("outcome")&&!"DRAFT".equals(values.get("STATUS")))throw new IllegalArgumentException("Outcome starts DRAFT");
        if(resource.equals("org")&&!scope.organizations().contains(id(request.parentId)))throw new AccessDeniedException("Parent organization scope required");
        if(values.get("SUPERSEDES_ID")!=null){var previous=requiredRow(dataset,resource,values.get("SUPERSEDES_ID").toString(),capability,start,end);String identity=values.containsKey("EMPLOYEE_ID")?"EMPLOYEE_ID":values.containsKey("CHILD_ID")?"CHILD_ID":null;if(identity==null||!Objects.equals(previous.get(identity),values.get(identity))||new BigDecimal(values.get("REVISION").toString()).compareTo(new BigDecimal(previous.get("REVISION").toString()).add(BigDecimal.ONE))!=0)throw new IllegalArgumentException("Correction chain identity/revision");}
        for(String ref:List.of("MANAGER_ID","PARENT_ID","ORG_ID","PROJECT_ID"))if(values.get(ref)!=null){String target=ref.equals("MANAGER_ID")?"employee":ref.equals("PROJECT_ID")?"project":"org";requiredRow(dataset,target,values.get(ref).toString(),capability,start,end);}
        if(!values.containsKey("ID"))values.put("ID",UUID.randomUUID().toString());id(String.valueOf(values.get("ID")));
        for(String col:r.columns())if(!r.nullable().contains(col)&&!values.containsKey(col))throw new IllegalArgumentException("Required field missing");
        var args=new ArrayList<Object>();args.add(dataset);for(int i=0;i<r.columns().length;i++){String col=r.columns()[i];Object v=values.get(col);if(v==null&&!r.nullable().contains(col))throw new IllegalArgumentException("Required field missing");args.add(typed(v,r.types()[i]));}
        db.update("INSERT INTO "+r.table()+" (DATASET_ID,"+Arrays.stream(r.columns()).map(Emp3Catalog::quoted).collect(Collectors.joining(","))+") VALUES ("+String.join(",",Collections.nCopies(args.size(),"?"))+")",args.toArray());
        // New definitions have no employee row yet; require the explicitly scoped parent org for attachment.
        if(resource.equals("org")){db.update("INSERT INTO E3_ORG_PARENT(DATASET_ID,ID,CHILD_ID,PARENT_ID,VALID_FROM,VALID_TO,REVISION,RECORDED_AT) VALUES (?,?,?,?,?,?,1,?)",dataset,UUID.randomUUID().toString(),values.get("ID"),request.parentId,typed(values.get("VALID_FROM"),"DATE"),typed(values.get("VALID_TO"),"DATE"),OffsetDateTime.now());}
        else if(resource.equals("employee")||resource.equals("job")||resource.equals("period")){if(scope.organizations().isEmpty())throw new AccessDeniedException("Scope required");}
        else if(resource.equals("employment")&&db.queryForObject("SELECT COUNT(*) FROM E3_ASSIGNMENT WHERE DATASET_ID=? AND EMPLOYEE_ID=?",Integer.class,dataset,values.get("EMPLOYEE_ID"))==0){if(request.parentId==null||!scope.organizations().contains(request.parentId))throw new AccessDeniedException("New employment requires scoped onboarding organization");}
        else requiredRow(dataset,resource,String.valueOf(values.get("ID")),capability,start,end);
        new Emp3Integrity(db).validate(dataset);advance(dataset);return Map.of("id",values.get("ID"),"version",request.expectedVersion+1,"mode","APPEND_ONLY");
    }
    static Object typed(Object value,String type){if(value==null)return null;String s=String.valueOf(value);if(s.length()>4000||s.indexOf('\0')>=0)throw new IllegalArgumentException("Field limit");return switch(type){case "DATE"->java.sql.Date.valueOf(LocalDate.parse(s));case "TIME"->OffsetDateTime.parse(s);case "NUM"->Emp3Calculator.value(new BigDecimal(s));default->s;};}
}
