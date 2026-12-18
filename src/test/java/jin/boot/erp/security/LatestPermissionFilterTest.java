package jin.boot.erp.security;

import java.util.List;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.mock.web.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LatestPermissionFilterTest {
 @AfterEach void clear(){SecurityContextHolder.clearContext();}
 private void developer(){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("fixture",null,List.of(new SimpleGrantedAuthority("ROLE_DEVELOPER"))));}
 @Test void developerRoleIsReloadedAndDowngradeCannotKeepGlobalAccess()throws Exception{
  developer();var users=mock(UserDetailsService.class);when(users.loadUserByUsername("fixture")).thenReturn(User.withUsername("fixture").password("unused").authorities("ROLE_OPERATOR","EMP_READ").build());
  var chain=mock(FilterChain.class);var request=new MockHttpServletRequest();request.setServletPath("/api/emp3/d/context");var response=new MockHttpServletResponse();
  new LatestPermissionFilter(users,"fixture").doFilter(request,response,chain);
  assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities()).extracting("authority").containsExactlyInAnyOrder("ROLE_OPERATOR","EMP_READ");verify(chain).doFilter(request,response);
 }
 @Test void developerReloadFailureNeverRunsBusinessChain()throws Exception{
  developer();var users=mock(UserDetailsService.class);when(users.loadUserByUsername("fixture")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("fixture"));
  var chain=mock(FilterChain.class);var request=new MockHttpServletRequest();request.setServletPath("/api/emp3/d/context");var response=new MockHttpServletResponse();
  new LatestPermissionFilter(users,"fixture").doFilter(request,response,chain);assertThat(response.getStatus()).isEqualTo(503);verifyNoInteractions(chain);
 }
}
