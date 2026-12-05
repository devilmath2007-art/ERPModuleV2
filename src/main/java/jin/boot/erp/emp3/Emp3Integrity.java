package jin.boot.erp.emp3;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Transactional invariants which Oracle row CHECKs cannot express. Dataset row is locked first. */
final class Emp3Integrity {
    private final JdbcTemplate db;
    Emp3Integrity(JdbcTemplate db){this.db=db;}
    void none(String sql,String dataset,String reason){if(db.queryForObject(sql,Integer.class,dataset)!=0)throw new IllegalArgumentException(reason);}
    void validate(String dataset){
        for(String table:List.of("EMPLOYMENT","COMPENSATION")){
            String extra=table.equals("COMPENSATION")?" AND A.COMPONENT=B.COMPONENT":"";
            none("SELECT COUNT(*) FROM E3_"+table+" A JOIN E3_"+table+" B ON B.DATASET_ID=A.DATASET_ID AND B.EMPLOYEE_ID=A.EMPLOYEE_ID AND B.ID>A.ID"+extra+" WHERE A.DATASET_ID=? AND A.VALID_FROM<NVL(B.VALID_TO,DATE '9999-12-31') AND B.VALID_FROM<NVL(A.VALID_TO,DATE '9999-12-31') AND NOT EXISTS (SELECT 1 FROM E3_"+table+" N WHERE N.DATASET_ID=A.DATASET_ID AND N.SUPERSEDES_ID IN (A.ID,B.ID))",dataset,"Overlapping history");
        }
        for(String table:List.of("ASSIGNMENT","REPORTING","COMPENSATION","SKILL_RECORD"))none("SELECT COUNT(*) FROM E3_"+table+" A WHERE A.DATASET_ID=? AND NOT EXISTS (SELECT 1 FROM E3_EMPLOYMENT E WHERE E.DATASET_ID=A.DATASET_ID AND E.EMPLOYEE_ID=A.EMPLOYEE_ID AND E.VALID_FROM<=A.VALID_FROM AND NVL(E.VALID_TO,DATE '9999-12-31')>=NVL(A.VALID_TO,DATE '9999-12-31'))",dataset,"History outside employment");
        none("SELECT COUNT(*) FROM E3_REPORTING A WHERE A.DATASET_ID=? AND NOT EXISTS (SELECT 1 FROM E3_EMPLOYMENT E WHERE E.DATASET_ID=A.DATASET_ID AND E.EMPLOYEE_ID=A.MANAGER_ID AND E.VALID_FROM<=A.VALID_FROM AND NVL(E.VALID_TO,DATE '9999-12-31')>=NVL(A.VALID_TO,DATE '9999-12-31'))",dataset,"Manager outside employment");
        none("SELECT COUNT(*) FROM E3_ASSIGNMENT A JOIN E3_ORG O ON O.DATASET_ID=A.DATASET_ID AND O.ID=A.ORG_ID WHERE A.DATASET_ID=? AND (A.VALID_FROM<O.VALID_FROM OR NVL(A.VALID_TO,DATE '9999-12-31')>NVL(O.VALID_TO,DATE '9999-12-31'))",dataset,"Assignment outside organization");
        none("SELECT COUNT(*) FROM E3_TIME_ENTRY A JOIN E3_TIME_ENTRY B ON B.DATASET_ID=A.DATASET_ID AND B.EMPLOYEE_ID=A.EMPLOYEE_ID AND B.WORK_ON=A.WORK_ON AND B.ID>A.ID WHERE A.DATASET_ID=? AND A.START_MINUTE<B.END_MINUTE AND B.START_MINUTE<A.END_MINUTE",dataset,"Overlapping work intervals");
        none("SELECT COUNT(*) FROM (SELECT T.DATASET_ID,T.EMPLOYEE_ID,T.PERIOD_ID,SUM(T.MINUTES) M FROM E3_TIME_ENTRY T WHERE T.DATASET_ID=? GROUP BY T.DATASET_ID,T.EMPLOYEE_ID,T.PERIOD_ID) X JOIN E3_LABOR_COST C ON C.DATASET_ID=X.DATASET_ID AND C.EMPLOYEE_ID=X.EMPLOYEE_ID AND C.PERIOD_ID=X.PERIOD_ID WHERE X.M>C.CAPACITY_MINUTES",dataset,"Capacity exceeded");
        none("SELECT COUNT(*) FROM E3_TIME_ENTRY T JOIN E3_PERIOD P ON P.DATASET_ID=T.DATASET_ID AND P.ID=T.PERIOD_ID WHERE T.DATASET_ID=? AND (T.WORK_ON<P.START_ON OR T.WORK_ON>=P.END_ON OR P.KIND<>'MONTH')",dataset,"Time outside monthly period");
        none("SELECT COUNT(*) FROM E3_APPRAISAL_ITEM I JOIN E3_APPRAISAL A ON A.DATASET_ID=I.DATASET_ID AND A.ID=I.APPRAISAL_ID JOIN E3_OBSERVATION O ON O.DATASET_ID=I.DATASET_ID AND O.ID=I.OBSERVATION_ID WHERE I.DATASET_ID=? AND (I.METRIC_ID<>O.METRIC_ID OR A.EMPLOYEE_ID<>O.EMPLOYEE_ID OR A.PERIOD_ID<>O.PERIOD_ID)",dataset,"Appraisal source mismatch");
        none("SELECT COUNT(*) FROM E3_OUTCOME O WHERE O.DATASET_ID=? AND O.STATUS='APPROVED' AND ABS(NVL((SELECT SUM(C.\"SHARE\") FROM E3_CONTRIBUTION C WHERE C.DATASET_ID=O.DATASET_ID AND C.OUTCOME_ID=O.ID),0)-1)>0.00000001",dataset,"Approved shares must conserve one");
        none("SELECT COUNT(*) FROM E3_CONTRIBUTION C WHERE C.DATASET_ID=? AND EXISTS (SELECT 1 FROM E3_CONTRIBUTION B WHERE B.DATASET_ID=C.DATASET_ID AND B.OUTCOME_ID=C.OUTCOME_ID AND B.EMPLOYEE_ID=C.APPROVER_ID)",dataset,"Beneficiary cannot approve shared outcome");
        graph(dataset,"ORG_PARENT","CHILD_ID","PARENT_ID");graph(dataset,"REPORTING","EMPLOYEE_ID","MANAGER_ID");
        var assignments=db.queryForList("SELECT ID,EMPLOYEE_ID,FTE,VALID_FROM,VALID_TO FROM E3_ASSIGNMENT A WHERE DATASET_ID=? AND NOT EXISTS (SELECT 1 FROM E3_ASSIGNMENT N WHERE N.DATASET_ID=A.DATASET_ID AND N.SUPERSEDES_ID=A.ID)",dataset);
        if(assignments.size()>20000)throw new IllegalArgumentException("Assignment validation limit");
        for(var a:assignments){LocalDate at=date(a.get("VALID_FROM"));java.math.BigDecimal sum=java.math.BigDecimal.ZERO;for(var b:assignments)if(a.get("EMPLOYEE_ID").equals(b.get("EMPLOYEE_ID"))&&contains(b,at))sum=sum.add((java.math.BigDecimal)b.get("FTE"));if(sum.compareTo(java.math.BigDecimal.ONE)>0)throw new IllegalArgumentException("FTE exceeds one");}
    }
    static LocalDate date(Object value){return value instanceof java.sql.Date d?d.toLocalDate():((java.sql.Timestamp)value).toLocalDateTime().toLocalDate();}
    static boolean contains(Map<String,Object> e,LocalDate at){return !date(e.get("VALID_FROM")).isAfter(at)&&(e.get("VALID_TO")==null||date(e.get("VALID_TO")).isAfter(at));}
    void graph(String dataset,String table,String child,String parent){
        var edges=db.queryForList("SELECT ID,"+child+","+parent+",VALID_FROM,VALID_TO FROM E3_"+table+" A WHERE DATASET_ID=? AND NOT EXISTS (SELECT 1 FROM E3_"+table+" N WHERE N.DATASET_ID=A.DATASET_ID AND N.SUPERSEDES_ID=A.ID)",dataset);
        if(edges.size()>10000)throw new IllegalArgumentException("Graph limit");var points=new TreeSet<LocalDate>();for(var e:edges){points.add(date(e.get("VALID_FROM")));if(e.get("VALID_TO")!=null)points.add(date(e.get("VALID_TO")));}
        for(var at:points){var map=new HashMap<String,String>();for(var e:edges)if(contains(e,at)){if(map.put((String)e.get(child),(String)e.get(parent))!=null)throw new IllegalArgumentException("Overlapping parent");}for(String node:map.keySet()){var seen=new HashSet<String>();for(String n=node;n!=null;n=map.get(n))if(!seen.add(n))throw new IllegalArgumentException("Temporal cycle");}}
    }
}
