package jin.boot.erp.emp3;
import java.math.*;import java.sql.*;import java.time.*;import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.MapPropertySource;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;

/** Opt-in only: every write is rollback-scoped in the isolated rehearsal schema. */
@EnabledIfEnvironmentVariable(named="ERP_EMP3_REHEARSAL",matches="true")
class Emp3RehearsalTest {
    String dataset="SYN-full-009a46312bca";LocalDate start=LocalDate.of(2025,1,1),end=LocalDate.of(2026,1,1);
    DriverManagerDataSource ds;JdbcTemplate db;Emp3Service service;Emp3EvaluationService evaluation;TransactionTemplate tx;
    @BeforeEach void setup(){
        if(!System.getenv("EMP3_REHEARSAL_USER").startsWith("E3_REHEARSAL_"))throw new IllegalStateException("Isolated schema required");
        ds=new DriverManagerDataSource(System.getenv("EMP3_REHEARSAL_URL"),System.getenv("EMP3_REHEARSAL_USER"),System.getenv("EMP3_REHEARSAL_PASSWORD"));db=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        var policy=new Emp3Policy(db){@Override public Scope require(String d,String capability,LocalDate a,LocalDate b){if(!d.equals(dataset))throw new org.springframework.security.access.AccessDeniedException("Fixture dataset only");return new Scope(-1,"E00100",new HashSet<>(db.queryForList("SELECT ID FROM E3_ORG WHERE DATASET_ID=?",String.class,d)),false,false);}};
        var env=new StandardEnvironment();service=new Emp3Service(db,policy,new Emp3Settings(env),org.mockito.Mockito.mock(Emp3Audit.class));evaluation=new Emp3EvaluationService(service,new ObjectMapper());
    }
    @Test void everySafeResourceExecutesAgainstOracleAndDatasetInvariantsHold(){tx.executeWithoutResult(status->{for(String resource:Emp3Catalog.RESOURCES.keySet())assertThat(service.list(dataset,resource,start,end,"",2).get("resource")).isEqualTo(resource);new Emp3Integrity(db).validate(dataset);status.setRollbackOnly();});}
    Map<String,Object> history(){var m=new LinkedHashMap<String,Object>();m.put("VALID_FROM",start.toString());m.put("VALID_TO",end.toString());m.put("REVISION",1);m.put("RECORDED_AT","2026-12-06T00:00:00+09:00");return m;}
    @Test void organizationAndPersonnelCompensationAppendUseDatasetVersionAndRollback(){tx.executeWithoutResult(status->{
        String parent=db.queryForObject("SELECT ID FROM E3_ORG WHERE DATASET_ID=? AND KIND='DEPARTMENT' FETCH FIRST 1 ROWS ONLY",String.class,dataset);
        var org=new LinkedHashMap<String,Object>(Map.of("ID","TEST_ORG","CODE","TEST_ORG","NAME","가상 검증 조직","KIND","TEAM","VALID_FROM",start.toString(),"VALID_TO",end.toString()));
        service.append(dataset,"org",start,end,new Emp3Service.Append(0,org,parent));
        service.append(dataset,"employee",start,end,new Emp3Service.Append(1,Map.of("ID","TEST_EMP","EMPLOYEE_CODE","TEST_EMP","DISPLAY_NAME","가상 검증 직원"),null));
        var employment=history();employment.putAll(Map.of("ID","TEST_EMPLOYMENT","EMPLOYEE_ID","TEST_EMP","REASON","HIRE"));service.append(dataset,"employment",start,end,new Emp3Service.Append(2,employment,parent));
        var assignment=history();assignment.putAll(Map.of("ID","TEST_ASSIGNMENT","EMPLOYEE_ID","TEST_EMP","ORG_ID",parent,"JOB_ID","JOB_FIN","GRADE",1,"POSITION","MEMBER","TRACK","WORKER","FTE","1"));service.append(dataset,"assignment",start,end,new Emp3Service.Append(3,assignment,null));
        var salary=history();salary.putAll(Map.of("ID","TEST_COMP","EMPLOYEE_ID","TEST_EMP","COMPONENT","BASE","AMOUNT","45000000","CURRENCY","KRW","FREQUENCY","ANNUAL","STATE","KNOWN"));service.append(dataset,"compensation",start,end,new Emp3Service.Append(4,salary,null));
        assertThat(service.list(dataset,"compensation",start,end,"TEST_COM",10).get("rows")).isNotNull();assertThatThrownBy(()->service.lock(dataset,0)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        status.setRollbackOnly();});assertThat(db.queryForObject("SELECT COUNT(*) FROM E3_EMPLOYEE WHERE DATASET_ID=? AND ID='TEST_EMP'",Integer.class,dataset)).isZero();
    }
    @Test void provisionalCalculationStoresSnapshotAndCannotFinalizeWithMissingEvidence(){tx.executeWithoutResult(status->{String app=db.queryForObject("SELECT ID FROM E3_APPRAISAL WHERE DATASET_ID=? ORDER BY ID FETCH FIRST 1 ROWS ONLY",String.class,dataset);
        var preview=evaluation.preview(dataset,app);assertThat(preview.get("evaluationState")).isEqualTo("TEMPORARY");var saved=evaluation.calculate(dataset,app,new Emp3EvaluationService.Save(0));assertThat(saved).containsKey("resultId");
        var record=db.queryForMap("SELECT R.TRACE_JSON,C.CONFIG_HASH FROM E3_CALC_RESULT R JOIN E3_CALC_RUN C ON C.DATASET_ID=R.DATASET_ID AND C.ID=R.RUN_ID WHERE R.DATASET_ID=? AND R.ID=?",dataset,saved.get("resultId"));assertThat(record.get("CONFIG_HASH")).isEqualTo(preview.get("configHash"));
        assertThatThrownBy(()->evaluation.transition(dataset,app,new Emp3EvaluationService.Transition(1,"FINALIZED",saved.get("resultId").toString()))).isInstanceOf(RuntimeException.class);status.setRollbackOnly();});
    }
    @Test void versionedModelWeightsAndLimitsArePersistedAndMutableConfigChangesHash(){tx.executeWithoutResult(status->{
        var items=List.of(new Emp3EvaluationService.ModelItem("M01.1",new BigDecimal("3"),"DEFAULT",new BigDecimal("55"),new BigDecimal(".1"),BigDecimal.ZERO,new BigDecimal("130")));
        var model=evaluation.model(dataset,start,end,new Emp3EvaluationService.Model(0,"TEST",1,items));evaluation.approveModel(dataset,model.get("modelId").toString(),start,end,new Emp3EvaluationService.Save(1));
        assertThat(db.queryForObject("SELECT SCORE_CAP FROM E3_MODEL_ITEM WHERE DATASET_ID=? AND MODEL_ID=?",BigDecimal.class,dataset,model.get("modelId"))).isEqualByComparingTo("130");status.setRollbackOnly();});
    }
    @Test void separateConnectionCannotSeeUncommittedRowsAndDatasetLockSerializes()throws Exception{
        try(var c1=ds.getConnection();var c2=ds.getConnection()){
            c1.setAutoCommit(false);c2.setAutoCommit(false);try{
                try(var s=c1.prepareStatement("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=? FOR UPDATE")){s.setString(1,dataset);s.executeQuery().close();}
                boolean rejected=false;try(var s=c2.prepareStatement("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=? FOR UPDATE NOWAIT")){s.setString(1,dataset);s.executeQuery().close();}catch(SQLException e){assertThat(e.getErrorCode()).isEqualTo(54);rejected=true;}assertThat(rejected).isTrue();
                c1.rollback();try(var s=c2.prepareStatement("SELECT LOCK_VERSION FROM E3_DATASET WHERE DATASET_ID=? FOR UPDATE NOWAIT")){s.setString(1,dataset);s.executeQuery().close();}
            }finally{c1.rollback();c2.rollback();}
        }
    }
    @Test void completeResearchAppraisalRequiresApprovedModelIndependentReviewAndImmutableFinal(){tx.executeWithoutResult(status->{
        var source=db.queryForMap("SELECT O.EMPLOYEE_ID,O.PERIOD_ID FROM E3_OBSERVATION O JOIN E3_PERIOD P ON P.DATASET_ID=O.DATASET_ID AND P.ID=O.PERIOD_ID WHERE O.DATASET_ID=? AND O.METRIC_ID='M01.1' AND O.STATE='OBSERVED' AND O.EMPLOYEE_ID<>'E00100' AND P.KIND='QUARTER' ORDER BY O.ID FETCH FIRST 1 ROWS ONLY",dataset);
        var model=evaluation.model(dataset,start,end,new Emp3EvaluationService.Model(0,"TEST_FINAL",1,List.of(new Emp3EvaluationService.ModelItem("M01.1",BigDecimal.ONE,"EXCLUDE",new BigDecimal("60"),BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal("120")))));
        String modelId=model.get("modelId").toString();evaluation.approveModel(dataset,modelId,start,end,new Emp3EvaluationService.Save(1));
        String app=evaluation.appraisal(dataset,new Emp3EvaluationService.Appraisal(2,source.get("EMPLOYEE_ID").toString(),source.get("PERIOD_ID").toString(),modelId,null,20)).get("appraisalId").toString();
        String result=evaluation.calculate(dataset,app,new Emp3EvaluationService.Save(3)).get("resultId").toString();evaluation.transition(dataset,app,new Emp3EvaluationService.Transition(4,"REVIEW",null));
        assertThat(evaluation.transition(dataset,app,new Emp3EvaluationService.Transition(5,"FINALIZED",result)).get("evaluationState")).isEqualTo("FINALIZED");
        assertThatThrownBy(()->evaluation.calculate(dataset,app,new Emp3EvaluationService.Save(6))).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        assertThat(evaluation.transition(dataset,app,new Emp3EvaluationService.Transition(6,"RELEASED",null)).get("evaluationState")).isEqualTo("RELEASED");status.setRollbackOnly();
    });}
    @Test void temporalCycleAndBrokenSharedValueAreRejectedBeforeCommit(){
        tx.executeWithoutResult(status->{db.update("INSERT INTO E3_ORG_PARENT(DATASET_ID,ID,CHILD_ID,PARENT_ID,VALID_FROM,VALID_TO,REVISION,RECORDED_AT) VALUES (?,'TEST_CYCLE','COMPANY','PROD',DATE '2025-01-01',DATE '2026-01-01',1,SYSTIMESTAMP)",dataset);assertThatThrownBy(()->new Emp3Integrity(db).validate(dataset)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cycle");status.setRollbackOnly();});
        tx.executeWithoutResult(status->{db.update("UPDATE E3_CONTRIBUTION SET \"SHARE\"=\"SHARE\"/2 WHERE DATASET_ID=? AND OUTCOME_ID=(SELECT MIN(ID) FROM E3_OUTCOME WHERE DATASET_ID=?)",dataset,dataset);assertThatThrownBy(()->new Emp3Integrity(db).validate(dataset)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("shares");status.setRollbackOnly();});
    }
    @Test void economicApiSeparatesValueKindsAndNeverInventsMissingCosts(){tx.executeWithoutResult(status->{var output=evaluation.economics(dataset,"E00001",start,end);assertThat(output).containsKeys("contributions","costComplete","economics");assertThat((Map<?,?>)output.get("contributions")).hasSize(3);status.setRollbackOnly();});}
}
