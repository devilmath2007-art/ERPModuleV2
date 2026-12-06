package jin.boot.erp.emp3;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.access.AccessDeniedException;
import static org.assertj.core.api.Assertions.*;

/** Only SELECTs existing ACCOUNT; test grants are new E3 rows in the test rollback transaction. */
@SpringBootTest(properties={"erp.browser.enabled=false","erp.audit.enabled=false"})
@Transactional
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="ERP_EMP3_GRANT_WRITE_INTEGRATION",matches="true")
class Emp3PolicyIntegrationTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean jin.boot.erp.emp3.Emp3Audit fixtureAudit;
    @Autowired JdbcTemplate db;@Autowired Emp3Policy policy;@Autowired Emp3Service service;@Autowired Emp3EvaluationService evaluations;
    String dataset="SYN-full-009a46312bca";LocalDate start=LocalDate.of(2025,1,1),end=LocalDate.of(2026,1,1);long actor;
    @BeforeEach void principal(){var account=db.queryForList("SELECT ID,USERNAME FROM ACCOUNT WHERE ENABLED=1 AND REGISTRATION_PENDING=0 ORDER BY ID FETCH FIRST 1 ROWS ONLY");if(account.isEmpty())throw new IllegalStateException("Enabled account needed for rollback-scoped policy test");actor=((Number)account.getFirst().get("ID")).longValue();SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(account.getFirst().get("USERNAME"),null,List.of(new SimpleGrantedAuthority("ROLE_DEVELOPER"))));}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    void grant(String cap,String org,String kind){db.update("INSERT INTO E3_ACCESS_GRANT(DATASET_ID,ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO) VALUES (?,?,?,?,?,?,DATE '2021-01-01',DATE '2030-01-01')",dataset,UUID.randomUUID().toString(),actor,cap,kind,org);}
    String department(){return db.queryForObject("SELECT ID FROM E3_ORG WHERE DATASET_ID=? AND KIND='DEPARTMENT' ORDER BY ID FETCH FIRST 1 ROWS ONLY",String.class,dataset);}
    @Test void systemDeveloperHasNoImplicitHrSalaryOrEvaluationAccess(){for(String cap:List.of("HR_PROFILE_READ","COMPENSATION_READ","APPRAISAL_READ"))assertThatThrownBy(()->policy.require(dataset,cap,start,end)).isInstanceOf(AccessDeniedException.class);}
    @Test void realOracleRowScopeFieldMaskingAndPermissionRevocation(){String org=department();grant("HR_PROFILE_READ",org,"ORG");var response=service.list(dataset,"assignment",start,end,"",100);var rows=(List<Map<String,Object>>)response.get("rows");assertThat(rows).isNotEmpty();for(var r:rows)assertThat(r.get("ORG_ID")).isEqualTo(org);
        assertThatThrownBy(()->service.list(dataset,"compensation",start,end,"",10)).isInstanceOf(AccessDeniedException.class);
        db.update("UPDATE E3_ACCESS_GRANT SET VALID_TO=TRUNC(SYSDATE) WHERE DATASET_ID=? AND ACTOR_ACCOUNT_ID=?",dataset,actor);
        assertThatThrownBy(()->service.list(dataset,"assignment",start,end,"",10)).isInstanceOf(AccessDeniedException.class);
    }
    @Test void syntheticMappingDoesNotEnableSelfAndDatasetIdorFails(){grant("HR_PROFILE_READ",null,"SELF");assertThatThrownBy(()->policy.require(dataset,"HR_PROFILE_READ",start,end)).isInstanceOf(AccessDeniedException.class);assertThatThrownBy(()->policy.require("SYN-other","HR_PROFILE_READ",start,end)).isInstanceOf(AccessDeniedException.class);}
    @Test void sensitiveObservationValuesAreNotReturnedViaGenericResearchQuery(){String org=department();grant("APPRAISAL_READ",org,"ORG");var response=service.list(dataset,"observation",start,end,"",100);for(var row:(List<Map<String,Object>>)response.get("rows")){assertThat(row).doesNotContainKeys("EVIDENCE_REF","RATER_LEVEL");String type=db.queryForObject("SELECT CALC_TYPE FROM E3_METRIC WHERE DATASET_ID=? AND ID=?",String.class,dataset,row.get("METRIC_ID"));assertThat(type).isNotEqualTo("ECONOMIC");}}
    @Test void outOfScopeRecordAndHistoricalGrantDoNotExpandScope(){String org=department();grant("HR_PROFILE_READ",org,"ORG");String other=db.queryForObject("SELECT EMPLOYEE_ID FROM E3_ASSIGNMENT WHERE DATASET_ID=? AND ORG_ID<>? AND VALID_FROM<=DATE '2025-01-01' AND (VALID_TO IS NULL OR VALID_TO>=DATE '2026-01-01') FETCH FIRST 1 ROWS ONLY",String.class,dataset,org);assertThatThrownBy(()->service.requiredRow(dataset,"employee",other,"HR_PROFILE_READ",start,end)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);db.update("UPDATE E3_ACCESS_GRANT SET VALID_FROM=DATE '2025-06-01' WHERE DATASET_ID=? AND ACTOR_ACCOUNT_ID=?",dataset,actor);assertThatThrownBy(()->policy.require(dataset,"HR_PROFILE_READ",start,end)).isInstanceOf(AccessDeniedException.class);}
}
