package jin.boot.erp;

import java.net.*;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="ERP_ANALYTICS_ENABLED=false")
@Import(SecurityTestAccounts.class)
class AnalyticsReadIntegrationTest {
    @LocalServerPort int port;
    @Test void readPermissionAppliesToOperatorUserDeveloperAndDisabledModeIsIsolated() throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/analytics/emp2/distribution")).GET().build();
        assertThat(HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(401);
        assertThat(SecurityTestAccounts.login(port,false,"operator-read-test").send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        for(String name:new String[]{"security-test","user-read-test"}) {
            var session=SecurityTestAccounts.login(port,false,name);
            assertThat(session.send(request,HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(503);
            assertThat(session.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/dept/selectAll")).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        }
    }
}
