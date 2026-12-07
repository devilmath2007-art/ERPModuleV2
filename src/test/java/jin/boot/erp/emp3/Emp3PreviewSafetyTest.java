package jin.boot.erp.emp3;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import jakarta.servlet.FilterChain;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class Emp3PreviewSafetyTest {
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
