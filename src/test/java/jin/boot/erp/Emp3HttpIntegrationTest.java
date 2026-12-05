package jin.boot.erp;
import java.net.*;import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"erp.audit.enabled=false","erp.browser.enabled=false"})
@Import(SecurityTestAccounts.class)
class Emp3HttpIntegrationTest {
 @LocalServerPort int port;
 @Test void newRoutesDenyAllUnassignedRolesAndKeepLegacyReads()throws Exception{
  String path="/api/emp3/SYN-full-009a46312bca/records/compensation?start=2025-01-01&end=2026-01-01";
  var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).GET().build();
  assertThat(HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(401);
  for(String name:new String[]{"security-test","operator-read-test","user-read-test"}){
   var client=SecurityTestAccounts.login(port,false,name);var response=client.send(request,HttpResponse.BodyHandlers.ofString());assertThat(response.statusCode()).isEqualTo(403);assertThat(response.body()).doesNotContain("AMOUNT","DB_PASSWORD","SELECT ");
   assertThat(client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/emp3/SYN-full-009a46312bca/records/employee?start=2025-01-01&end=2026-01-01")).POST(HttpRequest.BodyPublishers.ofString("{}")).header("Content-Type","application/json").build(),HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
  }
  var developer=SecurityTestAccounts.login(port,false,"security-test");assertThat(developer.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/dept/selectAll")).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
 }
}
