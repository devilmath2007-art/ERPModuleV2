package jin.boot.erp.emp3;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import jakarta.servlet.FilterChain;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class Emp3PreviewSafetyTest {
 @Test void expiryCommandOnlyInvalidatesInMemoryFixtureSessions(){var session=mock(jakarta.servlet.http.HttpSession.class);Emp3UiServer.sessions.put("fixture-session",session);Emp3UiServer.expireSessions();verify(session).invalidate();assertThat(Emp3UiServer.sessions).isEmpty();}
 @Test void previewCannotReadOperationalModulesOrEnumerateRealUsernames()throws Exception{
  var filter=new Emp3UiServer.Fixture().readOnlyRequests().getFilter();
  for(String path:java.util.List.of("/api/dept","/api/emp","/api/emp2","/api/admin/accounts","/api/auth/check-username")){var request=new MockHttpServletRequest("GET",path);var response=new MockHttpServletResponse();var chain=mock(FilterChain.class);filter.doFilter(request,response,chain);assertThat(response.getStatus()).isEqualTo(404);verifyNoInteractions(chain);}
 }
 @Test void registrationAndNonEmp3WritesNeverReachRealAccountOrBusinessServices()throws Exception{
  var filter=new Emp3UiServer.Fixture().readOnlyRequests().getFilter();
  for(var request:java.util.List.of(new MockHttpServletRequest("GET","/register"),new MockHttpServletRequest("POST","/register"),new MockHttpServletRequest("POST","/api/dept"),new MockHttpServletRequest("PUT","/api/emp2/1"),new MockHttpServletRequest("POST","/api/emp3/SYN-full-009a46312bca/sensitivity/extra"))){var response=new MockHttpServletResponse();var chain=mock(FilterChain.class);filter.doFilter(request,response,chain);assertThat(response.getStatus()).isEqualTo(405);verifyNoInteractions(chain);}
 }
 @Test void previewBindRejectsWildcardPublicUnassignedAndImplicitLan()throws Exception{
  assertThat(Emp3UiServer.previewAddress("Local","127.0.0.1")).isEqualTo("127.0.0.1");
  for(String address:java.util.List.of("0.0.0.0","8.8.8.8","127.0.0.1","192.168.254.253")){assertThatThrownBy(()->Emp3UiServer.previewAddress("Lan",address)).isInstanceOf(IllegalArgumentException.class);}
  assertThatThrownBy(()->Emp3UiServer.previewAddress("Local","172.30.1.17")).isInstanceOf(IllegalArgumentException.class);
 }
 @Test void previewBlocksEveryBusinessWriteBeforeTheChainCanReachOracle()throws Exception{
  var filter=new Emp3UiServer.Fixture().readOnlyRequests().getFilter();
  for(String method:java.util.List.of("POST","PUT","PATCH","DELETE")){
   var request=new MockHttpServletRequest(method,"/api/emp3/SYN-full-009a46312bca/appraisals/example/calculate");
   var response=new MockHttpServletResponse();var chain=mock(FilterChain.class);
   filter.doFilter(request,response,chain);assertThat(response.getStatus()).isEqualTo(405);verifyNoInteractions(chain);
  }
 }
 @Test void readOnlyQueriesAndLoginCanStillReachTheirExistingSecurityFilters()throws Exception{
  var filter=new Emp3UiServer.Fixture().readOnlyRequests().getFilter();
  for(var request:java.util.List.of(new MockHttpServletRequest("GET","/api/emp3/SYN-full-009a46312bca/analysis"),new MockHttpServletRequest("POST","/login"))){
   var response=new MockHttpServletResponse();var chain=mock(FilterChain.class);filter.doFilter(request,response,chain);verify(chain).doFilter(request,response);
  }
 }
 @Test void onlyExactReadOnlySensitivityPostReachesCsrfAndAuthentication()throws Exception{var filter=new Emp3UiServer.Fixture().readOnlyRequests().getFilter();var request=new MockHttpServletRequest("POST","/api/emp3/SYN-full-009a46312bca/sensitivity");var response=new MockHttpServletResponse();var chain=mock(FilterChain.class);filter.doFilter(request,response,chain);verify(chain).doFilter(request,response);}
}
