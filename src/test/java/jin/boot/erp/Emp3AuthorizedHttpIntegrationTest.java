package jin.boot.erp;
import java.net.*;import java.net.http.*;import java.time.*;import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import jin.boot.erp.emp3.Emp3Policy;
import static org.assertj.core.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"erp.audit.enabled=false","erp.browser.enabled=false"})
@Import({SecurityTestAccounts.class,Emp3AuthorizedHttpIntegrationTest.Fixture.class})
class Emp3AuthorizedHttpIntegrationTest {
 @org.springframework.test.context.bean.override.mockito.MockitoBean jin.boot.erp.emp3.Emp3Audit fixtureAudit;
 @LocalServerPort int port;
 static volatile boolean revoked;
 @TestConfiguration static class Fixture {
  @Bean @Primary Emp3Policy fixtureHrScope(JdbcTemplate db){return new Emp3Policy(db){@Override public Scope require(String dataset,String capability,LocalDate start,LocalDate end){
   if(revoked||!dataset.equals("SYN-full-009a46312bca")||!capability.equals("HR_PROFILE_READ"))throw new AccessDeniedException("Fixture denies");return new Scope(-1,null,Set.of("FIN"),false,false);
  }};}
 }
 @Test void authorizedSafeReadUsesRowScopeMasksFieldsAndRevocationAppliesOnNextRequest()throws Exception{
  revoked=false;try{var client=SecurityTestAccounts.login(port,false,"security-test");String base="http://localhost:"+port+"/api/emp3/SYN-full-009a46312bca";
   var request=HttpRequest.newBuilder(URI.create(base+"/records/assignment?start=2025-01-01&end=2026-01-01&limit=2")).GET().build();
   var response=client.send(request,HttpResponse.BodyHandlers.ofString());assertThat(response.statusCode()).isEqualTo(200);var body=new tools.jackson.databind.ObjectMapper().readTree(response.body());assertThat(body.path("rows").size()).isEqualTo(2);for(var row:body.path("rows"))assertThat(row.path("ORG_ID").asText()).isEqualTo("FIN");assertThat(body.path("next").asText()).isNotEmpty();
   var denied=client.send(HttpRequest.newBuilder(URI.create(base+"/records/compensation?start=2025-01-01&end=2026-01-01")).GET().build(),HttpResponse.BodyHandlers.ofString());assertThat(denied.statusCode()).isEqualTo(403);assertThat(denied.body()).doesNotContain("AMOUNT","SALARY");
   var dictionary=client.send(HttpRequest.newBuilder(URI.create(base+"/dictionary?start=2025-01-01&end=2026-01-01")).GET().build(),HttpResponse.BodyHandlers.ofString());assertThat(dictionary.statusCode()).isEqualTo(200);assertThat(dictionary.body()).doesNotContain("COMPENSATION_READ");
   revoked=true;assertThat(client.send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
  }finally{revoked=false;}
 }
}
