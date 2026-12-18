package jin.boot.erp.emp3;
import java.time.*;import java.util.*;
import org.junit.jupiter.api.*;import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
class Emp3EmployeeReportTest {
 final String ds="SYN-fixture";final LocalDate at=LocalDate.parse("2025-12-31"),start=LocalDate.parse("2025-01-01"),end=LocalDate.parse("2026-01-01");
 final Emp3Service service=mock(Emp3Service.class);final Emp3Policy policy=mock(Emp3Policy.class);final JdbcTemplate db=mock(JdbcTemplate.class);final Emp3Audit audit=mock(Emp3Audit.class);
 final Emp3Workspace workspace=mock(Emp3Workspace.class);final Emp3EvaluationService evaluations=mock(Emp3EvaluationService.class);final Emp3Insights insights=mock(Emp3Insights.class);
 final Emp3Policy.Scope scope=new Emp3Policy.Scope(1,null,Set.of("RD"),false,false);
 final Map<String,List<Map<String,Object>>> sources=new HashMap<>();Emp3EmployeeReport reports;
 @BeforeEach void setup(){
  when(service.policy()).thenReturn(policy);when(service.database()).thenReturn(db);when(service.auditor()).thenReturn(audit);when(service.configuration()).thenReturn(new Emp3Settings(new MockEnvironment()));
  when(policy.require(anyString(),anyString(),any(),any())).thenReturn(scope);when(service.requiredRow(anyString(),eq("employee"),anyString(),anyString(),any(),any())).thenReturn(Map.of("ID","E1"));
  when(db.queryForObject(anyString(),eq(Long.class),eq(ds))).thenReturn(1L);
  when(workspace.chart(ds,at)).thenReturn(Map.of("employees",List.of(Map.of("id","E1","label","김철수","orgId","RD","organization","연구개발","grade","3","subtitle","연구원"))));
  when(workspace.rows(ds,"employee",at)).thenReturn(List.of(Map.of("ID","E1","DISPLAY_NAME","김철수","EMPLOYEE_CODE","SYN-E1")));
  when(service.listEmployee(eq(ds),anyString(),any(),any(),anyString(),eq(100),eq("E1"))).thenAnswer(call->Map.of("rows",sources.getOrDefault(call.getArgument(1),List.of()),"next",""));
  reports=new Emp3EmployeeReport(service,workspace,new Emp3Analysis(service,evaluations),evaluations,insights);
 }
 @Test void profileOnlyNeverInvokesSensitiveServicesAndShowsUnavailable(){var out=reports.report(ds,at,"E1");assertThat(out).containsEntry("economicAvailable",false).containsEntry("evaluations",List.of()).containsEntry("compensation",List.of());assertThat(out.get("employee").toString()).contains("김철수","SYN-E1","재직");verifyNoInteractions(evaluations,insights);verify(audit).read(1,1);}
 @Test void candidatesMatchNameOrCodeAndRestrictDepartment(){assertThat(reports.candidates(ds,at,"RD","김철수")).hasSize(1);assertThat(reports.candidates(ds,at,"RD","SYN-E1")).hasSize(1);assertThat(reports.candidates(ds,at,"FIN","김철수")).isEmpty();assertThat(reports.candidates(ds,at,"","미등록")).isEmpty();}
 @Test void temporaryEvaluationPreservesMissingEstimatedAndDefaultShares(){
  when(policy.has(eq(ds),eq("APPRAISAL_READ"),any(),any())).thenReturn(true);
  sources.put("appraisal",List.of(Map.of("ID","A1","EMPLOYEE_ID","E1","MODEL_ID","RD","PERIOD_ID","Q1","REVISION","1","STATUS","REVIEW")));
  var preview=Map.<String,Object>of("evaluationState","TEMPORARY","workflowState","REVIEW","inputs",List.of(Map.of("state","ESTIMATED"),Map.of("state","MISSING")),"calculation",Map.of("defaultShare","0.2","missingShare","0.3"));when(evaluations.preview(ds,"A1")).thenReturn(preview);
  var out=reports.report(ds,at,"E1");assertThat(out.get("evaluations").toString()).contains("TEMPORARY","REVIEW","ESTIMATED","MISSING","defaultShare");verifyNoInteractions(insights);
 }
 @Test void financialPreviewIsRestrictedWithoutBypassingItsRowCheck(){
  when(policy.has(eq(ds),eq("APPRAISAL_READ"),any(),any())).thenReturn(true);sources.put("appraisal",List.of(Map.of("ID","A1","EMPLOYEE_ID","E1","MODEL_ID","ECONOMIC","PERIOD_ID","Q1","REVISION","1","STATUS","REVIEW")));
  when(evaluations.context(ds,"A1","APPRAISAL_READ")).thenThrow(new AccessDeniedException("Financial row denied"));assertThat(reports.report(ds,at,"E1").get("evaluations").toString()).contains("restricted=true");verify(evaluations,never()).preview(anyString(),anyString());
 }
 @Test void fullPermissionsReuseContributionAndCompensationAndStoredFinalState(){
  when(policy.has(eq(ds),anyString(),any(),any())).thenReturn(true);sources.put("compensation",List.of(Map.of("EMPLOYEE_ID","E1","AMOUNT","100")));
  when(insights.contributionTrace(ds,"E1",start,end)).thenReturn(Map.of("economics",Map.of("costComplete",false),"trace",List.of()));var out=reports.report(ds,at,"E1");assertThat(out).containsEntry("economicAvailable",true);assertThat(out.get("compensation").toString()).contains("100");verify(insights).contributionTrace(ds,"E1",start,end);
 }
 @Test void auditFailureAndRevokedPermissionNeverReturnReport(){doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)).when(audit).read(1,1);assertThatThrownBy(()->reports.report(ds,at,"E1")).isInstanceOf(ResponseStatusException.class);reset(audit);when(policy.has(eq(ds),eq("APPRAISAL_READ"),any(),any())).thenReturn(false,true);assertThatThrownBy(()->reports.report(ds,at,"E1")).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(audit);}
 @Test void sourceChangeFailsInsteadOfMixingVersions(){when(db.queryForObject(anyString(),eq(Long.class),eq(ds))).thenReturn(1L,2L);assertThatThrownBy(()->reports.report(ds,at,"E1")).isInstanceOf(ResponseStatusException.class);verifyNoInteractions(audit);}
 @Test void duplicateNamesStayAsCandidatesUntilCodeSelection(){
  var node1=Map.<String,Object>of("id","E1","orgId","RD","organization","연구개발","grade","3","subtitle","연구원");var node2=new HashMap<>(node1);node2.put("id","E2");
  when(workspace.chart(ds,at)).thenReturn(Map.of("employees",List.of(node1,node2)));when(workspace.rows(ds,"employee",at)).thenReturn(List.of(Map.of("ID","E1","DISPLAY_NAME","김철수","EMPLOYEE_CODE","SYN-E1"),Map.of("ID","E2","DISPLAY_NAME","김철수","EMPLOYEE_CODE","SYN-E2")));
  assertThat(reports.candidates(ds,at,"RD","김철수")).hasSize(2);assertThat(reports.candidates(ds,at,"RD","SYN-E2")).hasSize(1);verifyNoInteractions(evaluations);
 }
 @Test void trendUsesExistingAnalysisWithoutMixingPeriodKindsAndDepartmentGroupsAreFiltered(){
  var engine=mock(Emp3Analysis.class);when(engine.exact(anyMap())).thenAnswer(c->c.getArgument(0));reports=new Emp3EmployeeReport(service,workspace,engine,evaluations,insights);
  var apps=List.of(Map.<String,Object>of("PERIOD_ID","Q1","EMPLOYEE_ID","E1"),Map.<String,Object>of("PERIOD_ID","Q2","EMPLOYEE_ID","E1"),Map.<String,Object>of("PERIOD_ID","M1","EMPLOYEE_ID","E1"));sources.put("appraisal",apps);
  when(engine.all(ds,"appraisal",start,end,1000)).thenReturn(apps);
  when(engine.all(ds,"period",start,end,500)).thenReturn(List.of(Map.of("ID","Q1","KIND","QUARTER","START_ON","2025-01-01","END_ON","2025-04-01"),Map.of("ID","Q2","KIND","QUARTER","START_ON","2025-04-01","END_ON","2025-07-01"),Map.of("ID","M1","KIND","MONTH","START_ON","2025-01-01","END_ON","2025-02-01")));
  for(String id:List.of("Q1","Q2"))for(String who:List.of("E1",""))when(engine.report(ds,id,who,"")).thenReturn(Map.of("period",id,"start","2025-01-01","end","2025-07-01","unit","score points","basis","research","rows",List.of(Map.of("employee","E1")),"groups",List.of(Map.of("organizationId","RD","mean","80"),Map.of("organizationId","OTHER","mean","20"))));
  var trend=reports.analysis(ds,at,"E1","RD",start,end,true);assertThat((List<?>)trend.get("frames")).hasSize(2);verify(engine).report(ds,"Q1","E1","");verify(engine).report(ds,"Q2","E1","");verify(engine,never()).report(eq(ds),eq("M1"),anyString(),anyString());
  var stats=reports.analysis(ds,at,"","RD",start,end,false);var frames=(List<Map<String,Object>>)stats.get("frames");assertThat(frames).hasSize(1);assertThat(frames.getFirst().get("groups").toString()).contains("RD").doesNotContain("OTHER");assertThat(frames.getFirst().get("rows")).isEqualTo(List.of());verifyNoInteractions(evaluations,insights);
 }
 @Test void deniedAnalysisScopeAndAuditFailureNeverReturnFrames(){
  assertThatThrownBy(()->reports.analysis(ds,at,"","FORBIDDEN",start,end,false)).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(db,audit);
  var engine=mock(Emp3Analysis.class);reports=new Emp3EmployeeReport(service,workspace,engine,evaluations,insights);when(engine.all(anyString(),anyString(),any(),any(),anyInt())).thenReturn(List.of());doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)).when(audit).read(1,0);
  assertThatThrownBy(()->reports.analysis(ds,at,"E1","RD",start,end,true)).isInstanceOf(ResponseStatusException.class);
 }
 @Test void performanceDeniesUnknownOrganizationAndNeverQueriesFinance(){
  assertThatThrownBy(()->reports.performance(ds,at,"FORBIDDEN",start,end)).isInstanceOf(AccessDeniedException.class);
  verifyNoInteractions(insights,db,audit);
 }
 @Test void performanceReturnsOnlySelectedOrgSourcesAndPreservesAuditFailure(){
  var engine=mock(Emp3Analysis.class);when(engine.exact(anyMap())).thenAnswer(c->c.getArgument(0));reports=new Emp3EmployeeReport(service,workspace,engine,evaluations,insights);
  when(engine.all(ds,"appraisal",start,end,1000)).thenReturn(List.of(Map.of("PERIOD_ID","Q1")));
  when(engine.all(ds,"period",start,end,500)).thenReturn(List.of(Map.of("ID","Q1","KIND","QUARTER","START_ON","2025-01-01","END_ON","2025-04-01")));
  when(engine.report(ds,"Q1","","")).thenReturn(Map.of("period","Q1","start","2025-01-01","end","2025-04-01","unit","score points","basis","existing calculation","groups",List.of(Map.of("organizationId","RD")),"rows",List.of(Map.of("organizationId","RD","preview",Map.of("inputs",List.of(Map.of("target","100","actual","80")))),Map.of("organizationId","OTHER","preview",Map.of("secret","blocked")))));
  var result=reports.performance(ds,at,"RD",start,end);
  assertThat(result).containsEntry("performance",true);assertThat(result.get("frames").toString()).contains("target=100","actual=80").doesNotContain("OTHER","secret");verifyNoInteractions(insights);
  doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)).when(audit).read(1,1);
  assertThatThrownBy(()->reports.performance(ds,at,"RD",start,end)).isInstanceOf(ResponseStatusException.class);
 }

 @Test void explicitReportPeriodDoesNotReplaceProfileReferenceDate(){
  var stop=LocalDate.parse("2025-04-01");var out=reports.reportWindow(ds,at,"E1",start,stop);
  assertThat(out).containsEntry("asOf","2025-12-31").containsEntry("start","2025-01-01").containsEntry("end","2025-04-01");
  verify(policy,atLeast(2)).require(ds,"HR_PROFILE_READ",at,end);verify(policy,never()).require(ds,"HR_PROFILE_READ",at,stop);
 }
 @Test void analysisWithoutSourceReturnsEmptyFramesAndNoInventedScores(){
  var engine=mock(Emp3Analysis.class);when(engine.exact(anyMap())).thenAnswer(c->c.getArgument(0));when(engine.all(anyString(),anyString(),any(),any(),anyInt())).thenReturn(List.of());reports=new Emp3EmployeeReport(service,workspace,engine,evaluations,insights);
  assertThat(reports.analysis(ds,at,"","RD",start,end,false)).containsEntry("frames",List.of()).containsEntry("complete",true);verify(engine,never()).report(anyString(),anyString(),anyString(),anyString());verify(audit).read(1,0);
 }

}
