package jin.boot.erp.emp3;
import java.time.*;import java.util.*;import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;import static org.mockito.ArgumentMatchers.*;
class Emp3PolicyUnitTest {
 @AfterEach void clear(){SecurityContextHolder.clearContext();}
 @Test void readOnlyContextDoesNotExposeCompanyWideMutationCounter(){var db=mock(JdbcTemplate.class);var policy=mock(Emp3Policy.class);when(policy.has(anyString(),anyString(),any(),any())).thenAnswer(call->call.getArgument(1).equals("HR_PROFILE_READ"));var service=new Emp3Service(db,policy,mock(Emp3Settings.class),mock(Emp3Audit.class));var result=new Emp3Workspace(service).context("d",LocalDate.of(2025,1,1),LocalDate.of(2026,1,1));assertThat(result.get("version")).isEqualTo(0L);verifyNoInteractions(db);}
 @Test void currentDatabaseGrantsOverrideStaleRolesAndExpandOnlyAuthorizedHistoricalEdges(){
  var db=mock(JdbcTemplate.class);SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("fixture",null,List.of()));
  when(db.queryForList(startsWith("SELECT ID FROM ACCOUNT"),any(Object[].class))).thenReturn(List.of(Map.of("ID",7L)));
  when(db.queryForList(startsWith("SELECT SCOPE_KIND,ORG_ID"),any(Object[].class))).thenReturn(List.of(Map.of("SCOPE_KIND","ORG","ORG_ID","FIN")));
  when(db.queryForList(startsWith("SELECT S.EMPLOYEE_ID"),any(Object[].class))).thenReturn(List.of());
  when(db.queryForList(startsWith("SELECT CHILD_ID,PARENT_ID"),any(Object[].class))).thenReturn(List.of(Map.of("CHILD_ID","FIN_TEAM","PARENT_ID","FIN"),Map.of("CHILD_ID","OTHER","PARENT_ID","ROOT")));
  var policy=new Emp3Policy(db);var start=LocalDate.of(2025,1,1);var end=start.plusYears(1);assertThat(policy.require("d","HR_PROFILE_READ",start,end).organizations()).containsExactlyInAnyOrder("FIN","FIN_TEAM");
  when(db.queryForList(startsWith("SELECT SCOPE_KIND,ORG_ID"),any(Object[].class))).thenReturn(List.of());assertThatThrownBy(()->policy.require("d","HR_PROFILE_READ",start,end)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
 }
 @Test void developerHasAllEmp3CapabilitiesWithoutGrants(){
  var db=mock(JdbcTemplate.class);
  SecurityContextHolder.getContext().setAuthentication(
   UsernamePasswordAuthenticationToken.authenticated(
    "fixture",null,List.of(
     new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DEVELOPER"))));
  when(db.queryForList(startsWith("SELECT ID FROM ACCOUNT"),any(Object[].class)))
   .thenReturn(List.of(Map.of("ID",7L)));
  when(db.queryForList(
   startsWith("SELECT ID FROM E3_ORG"),eq(String.class),eq("d")))
   .thenReturn(List.of("FIN","HR","SALES"));
  when(db.queryForList(
   startsWith("SELECT S.EMPLOYEE_ID"),eq("d"),eq("7")))
   .thenReturn(List.of(Map.of("EMPLOYEE_ID","DEV_EMP")));
  var policy=new Emp3Policy(db);
  var start=LocalDate.of(2025,1,1);
  var end=start.plusDays(1);
  for(var cap:List.of("HR_PROFILE_READ","COMPENSATION_READ",
      "APPRAISAL_READ","HR_PROFILE_WRITE","APPRAISAL_WRITE",
      "APPRAISAL_APPROVE")){
   var scope=policy.require("d",cap,start,end);
   assertThat(scope.organizations()).containsExactlyInAnyOrder("FIN","HR","SALES");
   assertThat(scope.actor()).isEqualTo(7L);
   assertThat(scope.employee()).isEqualTo("DEV_EMP");
  }
  verify(db,never()).queryForList(
   startsWith("SELECT SCOPE_KIND,ORG_ID"),any(Object[].class));
 }
 @Test void developerWithoutEmployeeMappingCannotClaimReviewerIdentity(){
  var db=mock(JdbcTemplate.class);
  SecurityContextHolder.getContext().setAuthentication(
   UsernamePasswordAuthenticationToken.authenticated(
    "fixture",null,List.of(
     new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DEVELOPER"))));
  when(db.queryForList(startsWith("SELECT ID FROM ACCOUNT"),any(Object[].class)))
   .thenReturn(List.of(Map.of("ID",7L)));
  when(db.queryForList(
   startsWith("SELECT ID FROM E3_ORG"),eq(String.class),eq("d")))
   .thenReturn(List.of("FIN"));
  when(db.queryForList(
   startsWith("SELECT S.EMPLOYEE_ID"),eq("d"),eq("7")))
   .thenReturn(List.of());
  var scope=new Emp3Policy(db).require(
   "d","APPRAISAL_REVIEW",LocalDate.of(2025,1,1),LocalDate.of(2025,1,2));
  assertThat(scope.organizations()).containsExactly("FIN");
  assertThat(scope.employee()).isNull();
  assertThat(scope.self()).isFalse();
  assertThat(scope.assigned()).isFalse();
 }
 @Test void assignedReviewerIsBoundToTheExactAppraisalNotAnotherModelOfTheSamePerson(){var service=new Emp3Service(mock(JdbcTemplate.class),mock(Emp3Policy.class),mock(Emp3Settings.class),mock(Emp3Audit.class));var scope=new Emp3Policy.Scope(1,"reviewer",Set.of(),false,true);var start=LocalDate.of(2025,1,1);assertThat(service.filter("d",Emp3Catalog.get("appraisal"),scope,start,start.plusMonths(3)).sql()).contains("AP.ID=T.ID");assertThat(service.filter("d",Emp3Catalog.get("appraisal_item"),scope,start,start.plusMonths(3)).sql()).contains("AP.ID=T.APPRAISAL_ID");}
 @Test void supersededAssignmentsAreExcludedFromAuthorizationAndDateQueries(){var service=new Emp3Service(mock(JdbcTemplate.class),mock(Emp3Policy.class),mock(Emp3Settings.class),mock(Emp3Audit.class));var start=LocalDate.of(2025,1,1);assertThat(service.filter("d",Emp3Catalog.get("employee"),new Emp3Policy.Scope(1,null,Set.of("FIN"),false,false),start,start.plusDays(1)).sql()).contains("N.SUPERSEDES_ID=S.ID");assertThat(service.temporal(Emp3Catalog.get("assignment"),start,start.plusDays(1)).sql()).contains("N.SUPERSEDES_ID=T.ID");}
}
