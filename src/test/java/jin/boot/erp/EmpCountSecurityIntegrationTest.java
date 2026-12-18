package jin.boot.erp;

import java.net.*;import java.net.http.*;
import jin.boot.erp.emp3.Emp3Policy;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.access.AccessDeniedException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real security filter/CSRF, synthetic in-memory identity, no account/grant writes. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"ERP_CHATBOT_ENABLED=true","erp.browser.enabled=false"})
@Import(SecurityTestAccounts.class)
class EmpCountSecurityIntegrationTest {
    @LocalServerPort int port;
    @MockitoBean Emp3Policy policy;
    @MockitoBean jin.boot.erp.security.ChatbotUsePolicy usage;
    @org.junit.jupiter.api.BeforeEach void denyUsageByDefault(){
        doThrow(new AccessDeniedException("chatbot usage denied")).when(usage).require(any());
    }
    HttpResponse<String> post(HttpClient client,boolean csrf)throws Exception{
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/chatbot/emp-count"))
                .header("Content-Type","application/json");
        if(csrf){var r=client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());
            var token=new tools.jackson.databind.ObjectMapper().readTree(r.body());request.header(token.get("headerName").asText(),token.get("token").asText());}
        return client.send(request.POST(HttpRequest.BodyPublishers.ofString("{\"dataset\":\"SYN-fixture\",\"asOf\":\"2025-12-31\",\"message\":\"count\",\"revision\":0}")).build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void anonymousOtherRolesAndMissingCsrfAreBlocked()throws Exception{
        var anonymous=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        assertThat(post(anonymous,true).statusCode()).isEqualTo(401);
        for(String user:new String[]{"operator-read-test","user-read-test"})assertThat(post(SecurityTestAccounts.login(port,false,user),true).statusCode()).isEqualTo(403);
        assertThat(post(SecurityTestAccounts.login(port),false).statusCode()).isEqualTo(403);
        verifyNoInteractions(policy);
    }
    @Test void developerStillRequiresCurrentHrGrant()throws Exception{
        doReturn(new jin.boot.erp.security.ChatbotUsePolicy.Access(1,"fixture","DEVELOPER",999L,1L,true,"fixture"))
                .when(usage).require(any());
        when(policy.require(anyString(),anyString(),any(),any())).thenThrow(new AccessDeniedException("no HR grant"));
        var denied=post(SecurityTestAccounts.login(port),true);assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(denied.body()).doesNotContain("headcount","no HR grant");verify(policy).require(eq("SYN-fixture"),eq("HR_PROFILE_READ"),any(),any());
    }
}
