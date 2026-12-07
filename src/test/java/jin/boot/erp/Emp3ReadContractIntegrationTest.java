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
 @org.springframework.beans.factory.annotation.Autowired JdbcTemplate db;
 @org.springframework.test.context.bean.override.mockito.MockitoBean Emp3Audit audit;
 @TestConfiguration static class Fixture {
  @Bean @Primary Emp3Policy fullFixtureScope(JdbcTemplate db){return new Emp3Policy(db){@Override public Scope require(String dataset,String cap,LocalDate start,LocalDate end){var auth=SecurityContextHolder.getContext().getAuthentication();if(auth==null||!(auth.getName().equals("security-test")||auth.getName().equals("user-read-test")&&cap.endsWith("_READ"))||!dataset.equals("SYN-full-009a46312bca"))throw new AccessDeniedException("Fixture denies");return new Scope(-1,"E00100",new HashSet<>(db.queryForList("SELECT ID FROM E3_ORG WHERE DATASET_ID=?",String.class,dataset)),false,false);}};}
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
 @Test void improvedObservationAndManagementViewsKeepNamesAndServerBoundaries()throws Exception{
  var mapper=new tools.jackson.databind.ObjectMapper();var admin=SecurityTestAccounts.login(port);var reader=SecurityTestAccounts.login(port,false,"user-read-test");String window="?start=2025-01-01&end=2025-04-01";var summary=get(reader,"/observation-summary"+window);assertThat(summary.statusCode()).isEqualTo(200);var row=mapper.readTree(summary.body()).path("rows").get(0);assertThat(row.path("METRIC_NAME").asText()).isNotBlank();assertThat(row.path("UNIT").asText()).isNotBlank();String detail="/details/observation/"+row.path("ID").asText()+window;assertThat(get(reader,detail).statusCode()).isEqualTo(403);assertThat(get(admin,detail).statusCode()).isEqualTo(200);
  var trace=mapper.readTree(get(reader,"/employees/E00001/contribution-trace"+window).body());assertThat(trace.path("trace").size()).isGreaterThan(0);assertThat(trace.toString()).doesNotContain("internalId","outcomeId","sourceKey","evidence");java.math.BigDecimal sum=java.math.BigDecimal.ZERO;for(var entry:trace.path("trace"))sum=sum.add(new java.math.BigDecimal(entry.path("allocated").asText()));assertThat(sum).isEqualByComparingTo(trace.path("economics").path("attributedValue").asText());
  var manpower=get(reader,"/manpower"+window+"&asOf=2025-12-31");assertThat(manpower.statusCode()).isEqualTo(200);var tree=mapper.readTree(manpower.body());assertThat(tree.path("employees").size()).isEqualTo(100);assertThat(tree.path("organizations").get(0).has("totalFte")).isTrue();var rootId="";for(var node:tree.path("organizations"))if(node.path("subtitle").asText().equals("COMPANY"))rootId=node.path("id").asText();var expected=db.queryForObject("SELECT SUM(TOTAL_COST) FROM E3_LABOR_COST C JOIN E3_PERIOD P ON P.DATASET_ID=C.DATASET_ID AND P.ID=C.PERIOD_ID WHERE C.DATASET_ID='SYN-full-009a46312bca' AND P.START_ON>=DATE '2025-01-01' AND P.END_ON<=DATE '2025-04-01'",java.math.BigDecimal.class);boolean checked=false;for(var group:tree.path("organizationEconomics"))if(group.path("organization").asText().equals(rootId)){assertThat(group.path("complete").asBoolean()).isTrue();assertThat(new java.math.BigDecimal(group.path("totalCost").asText())).isEqualByComparingTo(expected);checked=true;}assertThat(checked).isTrue();
 }
 @Test void readonlySensitivityPostIsCsrfProtectedAndRepeatable()throws Exception{
  var client=SecurityTestAccounts.login(port,false,"user-read-test");var mapper=new tools.jackson.databind.ObjectMapper();String json="{\"period\":\"Q202501\",\"model\":\"WORKER\",\"weights\":{\"01.1\":\"15\"}}";
  var req=HttpRequest.newBuilder(URI.create(base()+"/sensitivity")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json));assertThat(client.send(req.build(),HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);
  var csrf=client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());var token=mapper.readTree(csrf.body());req.header(token.path("headerName").asText(),token.path("token").asText());var first=client.send(req.build(),HttpResponse.BodyHandlers.ofString());assertThat(first.statusCode()).isEqualTo(200);var second=client.send(req.build(),HttpResponse.BodyHandlers.ofString());assertThat(second.statusCode()).isEqualTo(200);assertThat(mapper.readTree(first.body())).isEqualTo(mapper.readTree(second.body()));assertThat(mapper.readTree(first.body()).path("temporary").asBoolean()).isTrue();
 }
}
