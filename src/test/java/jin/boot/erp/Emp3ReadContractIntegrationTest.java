package jin.boot.erp;
import java.net.*;import java.net.http.*;import java.time.*;import java.util.*;
import org.junit.jupiter.api.Test;import org.springframework.boot.test.context.*;import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.core.context.SecurityContextHolder;
import jin.boot.erp.emp3.*;import org.springframework.security.access.AccessDeniedException;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"erp.audit.enabled=false","erp.browser.enabled=false"})
@Import({SecurityTestAccounts.class,Emp3ReadContractIntegrationTest.Fixture.class})
class Emp3ReadContractIntegrationTest {
 @LocalServerPort int port;
 @org.springframework.test.context.bean.override.mockito.MockitoBean Emp3Audit audit;
 @TestConfiguration static class Fixture {
  @Bean @Primary Emp3Policy fullFixtureScope(JdbcTemplate db){return new Emp3Policy(db){@Override public Scope require(String dataset,String cap,LocalDate start,LocalDate end){var auth=SecurityContextHolder.getContext().getAuthentication();if(auth==null||!auth.getName().equals("security-test")||!dataset.equals("SYN-full-009a46312bca"))throw new AccessDeniedException("Fixture denies");return new Scope(-1,"E00100",new HashSet<>(db.queryForList("SELECT ID FROM E3_ORG WHERE DATASET_ID=?",String.class,dataset)),false,false);}};}
 }
 String base(){return "http://localhost:"+port+"/api/emp3/SYN-full-009a46312bca";}
 HttpResponse<String> get(HttpClient client,String path)throws Exception{return client.send(HttpRequest.newBuilder(URI.create(base()+path)).GET().build(),HttpResponse.BodyHandlers.ofString());}
 @Test void proxiedWorkspaceAndEvaluationServicesUseActualOracleWithMemoryAudit()throws Exception{
  var client=SecurityTestAccounts.login(port);var mapper=new tools.jackson.databind.ObjectMapper();var chart=get(client,"/chart?asOf=2025-12-31");assertThat(chart.statusCode()).isEqualTo(200);var body=mapper.readTree(chart.body());assertThat(body.path("organizations").size()).isEqualTo(23);assertThat(body.path("employees").size()).isEqualTo(100);assertThat(chart.body()).doesNotContain("AMOUNT","SALARY_ACCRUAL","TARGET","EVALUATOR_ID");
  var historical=get(client,"/chart?asOf=2021-06-30");assertThat(historical.statusCode()).isEqualTo(200);assertThat(historical.body()).contains("2021-06-30");
  var preview=get(client,"/appraisals/APE00001:Q202101/preview");assertThat(preview.statusCode()).isEqualTo(200);assertThat(mapper.readTree(preview.body()).path("calculation").path("trace").isArray()).isTrue();verify(audit,atLeastOnce()).read(-1,1);
 }
 @Test void datesAndFinancialDecimalsAreLosslessAndAuditFailureReleasesNoValues()throws Exception{
  var client=SecurityTestAccounts.login(port);var mapper=new tools.jackson.databind.ObjectMapper();String path="/records/compensation?start=2025-01-01&end=2026-01-01&limit=2";
  var response=get(client,path);assertThat(response.statusCode()).isEqualTo(200);var row=mapper.readTree(response.body()).path("rows").get(0);assertThat(row.path("AMOUNT").isString()).isTrue();assertThat(row.path("VALID_FROM").asText()).isEqualTo("2025-01-01");
  doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"mock audit failure")).when(audit).read(anyLong(),anyLong());
  var blocked=get(client,path);assertThat(blocked.statusCode()).isEqualTo(503);assertThat(blocked.body()).doesNotContain("AMOUNT","SALARY","mock audit failure");
 }
 @Test void analysisMatchesEngineAndSourceWithoutWriting()throws Exception{
  var client=SecurityTestAccounts.login(port);var mapper=new tools.jackson.databind.ObjectMapper();var response=get(client,"/analysis?period=Q202501&employee=E00001&compare=WORKER");assertThat(response.statusCode()).isEqualTo(200);var body=mapper.readTree(response.body());assertThat(body.path("rows").size()).isEqualTo(1);var row=body.path("rows").get(0);var direct=mapper.readTree(get(client,"/appraisals/"+row.path("appraisal").asText()+"/preview").body());assertThat(row.path("preview").path("calculation").path("provisionalScore").asText()).isEqualTo(direct.path("calculation").path("provisionalScore").asText());assertThat(row.path("preview").path("calculation").path("provisionalScore").isString()).isTrue();assertThat(body.path("start").asText()).isEqualTo("2025-01-01");assertThat(body.path("end").asText()).isEqualTo("2025-04-01");assertThat(row.path("comparison").path("model").asText()).isEqualTo("WORKER");assertThat(row.path("comparison").path("inputs").size()).isGreaterThan(0);assertThat(body.path("manpower").size()).isGreaterThan(0);
  assertThat(get(client,"/analysis?period=Q202501&compare=WORKER").statusCode()).isEqualTo(400);
 }
 @Test void newAnalysisEndpointDeniesSystemRoleAndFailsClosedOnAudit()throws Exception{
  var denied=get(SecurityTestAccounts.login(port,false,"operator-read-test"),"/analysis?period=Q202501&employee=E00001");assertThat(denied.statusCode()).isEqualTo(403);assertThat(denied.body()).doesNotContain("score","inputs","E00001");
  var anonymous=get(HttpClient.newHttpClient(),"/analysis?period=Q202501");assertThat(anonymous.statusCode()).isEqualTo(401);
  doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"mock audit failure")).when(audit).read(anyLong(),anyLong());var blocked=get(SecurityTestAccounts.login(port),"/analysis?period=Q202501&employee=E00001");assertThat(blocked.statusCode()).isEqualTo(503);assertThat(blocked.body()).doesNotContain("score","inputs","E00001");
 }
}
