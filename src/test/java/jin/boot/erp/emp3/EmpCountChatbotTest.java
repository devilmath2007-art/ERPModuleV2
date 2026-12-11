package jin.boot.erp.emp3;

import jin.boot.erp.analytics.AnalyticsClient;
import java.time.*;import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpStatus.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

class EmpCountChatbotTest {
    final String ds="SYN-fixture",org="SALES_T1";final LocalDate at=LocalDate.of(2025,12,31);
    final Emp3Service service=mock(Emp3Service.class);final Emp3Policy policy=mock(Emp3Policy.class);
    final Emp3Workspace workspace=mock(Emp3Workspace.class);final AnalyticsClient python=mock(AnalyticsClient.class);
    final MockHttpSession session=new MockHttpSession();final ObjectMapper mapper=new ObjectMapper();
    final Emp3Policy.Scope scope=new Emp3Policy.Scope(1,null,Set.of(org),false,false);
    EmpCountChatbot controller;
    @BeforeEach void setup(){
        auth("DEVELOPER");when(service.policy()).thenReturn(policy);
        when(policy.require(eq(ds),eq("HR_PROFILE_READ"),eq(at),eq(at.plusDays(1)))).thenReturn(scope);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업 가상 팀1")));
        when(workspace.chart(ds,at)).thenReturn(Map.of("asOf",at,"organizations",List.of(Map.of("id",org,"label","영업 가상 팀1","headcount",77L)),"employees",List.of("must-not-leave-java")));
        doAnswer(call->mapper.valueToTree(answer(call.getArgument(0)))).when(python).interpret(anyMap());
        controller=new EmpCountChatbot(service,workspace,python,true);
    }
    void auth(String role){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("server-user",null,List.of(new SimpleGrantedAuthority("ROLE_"+role))));}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    EmpCountChatbot.Request request(long revision){return new EmpCountChatbot.Request(ds,at,"질문",revision);}
    Map<String,Object> answer(Map<String,Object> payload){
        var answer=new HashMap<String,Object>();answer.putAll(Map.of("apiVersion",1,"requestId",payload.get("requestId"),"dataset",ds,"candidateVersion",payload.get("candidateVersion"),
                "status","ANALYSIS_READY","intent","EMP_COUNT","operations",List.of("COUNT"),"as_of",at.toString(),"measures",List.of("HEADCOUNT"),"message","fixture"));
        answer.putAll(Map.of("organizations",List.of(Map.of("dataset",ds,"id",org)),"missing_required",List.of(),"budget_used",1,"max_clarifications",3,"gate_allowed",false));return answer;
    }
    @Test void resetClearsServerConversationAndRestartsRevisionWithoutBusinessRead(){
        controller.turn(request(0),session);
        clearInvocations(service,policy,workspace,python);
        var reset=controller.reset(session);
        assertThat(((Map<?,?>)reset.getBody()).get("revision")).isEqualTo(0);
        assertThat(session.getAttribute("I01_COUNT")).isNull();
        verifyNoInteractions(service,policy,workspace,python);
        assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("revision")).isEqualTo(1L);
    }
    @Test void resetPostRequiresSessionCsrfTokenWithoutDatabaseOrServer() throws Exception {
        var repository=new org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository();
        var mvc=MockMvcBuilders.standaloneSetup(controller)
                .addFilters(new org.springframework.security.web.csrf.CsrfFilter(repository)).build();
        session.setAttribute("I01_COUNT","existing");
        var denied=mvc.perform(MockMvcRequestBuilders.post("/api/chatbot/emp-count/reset").session(session)).andReturn().getResponse();
        assertThat(denied.getStatus()).isEqualTo(403);
        assertThat(session.getAttribute("I01_COUNT")).isEqualTo("existing");
        var request=new org.springframework.mock.web.MockHttpServletRequest();request.setSession(session);
        var token=repository.generateToken(request);
        repository.saveToken(token,request,new org.springframework.mock.web.MockHttpServletResponse());
        new org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler().handle(request,
                new org.springframework.mock.web.MockHttpServletResponse(),()->token);
        var exposed=(org.springframework.security.web.csrf.CsrfToken)request.getAttribute(org.springframework.security.web.csrf.CsrfToken.class.getName());
        var allowed=mvc.perform(MockMvcRequestBuilders.post("/api/chatbot/emp-count/reset")
                .session(session).header(exposed.getHeaderName(),exposed.getToken())).andReturn().getResponse();
        assertThat(allowed.getStatus()).isEqualTo(200);
        assertThat(allowed.getHeader("Cache-Control")).contains("no-store");
        assertThat(session.getAttribute("I01_COUNT")).isNull();
        verifyNoInteractions(service,policy,workspace,python);
    }
    @Test void resetRejectsAnonymousAndOtherRolesWithoutTouchingSession(){
        session.setAttribute("I01_COUNT","preserve");
        for(String role:List.of("USER","OPERATOR")){
            auth(role);assertThatThrownBy(()->controller.reset(session)).isInstanceOf(AccessDeniedException.class);
            assertThat(session.getAttribute("I01_COUNT")).isEqualTo("preserve");
        }
        SecurityContextHolder.clearContext();
        assertThatThrownBy(()->controller.reset(session)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service,workspace,python);
    }
    @Test void onlyScopedChartHeadcountLeavesJavaAndPythonGetsNoStaff(){
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(result.get("headcount")).isEqualTo(77L);
        assertThat(result.keySet()).hasSize(7);assertThat(result.toString()).doesNotContain("must-not-leave-java");
        verify(python).interpret(argThat(p->p.keySet().equals(Set.of("requestId","dataset","businessDate","candidateVersion","organizations","messages"))));
        verify(policy,atLeast(3)).require(ds,"HR_PROFILE_READ",at,at.plusDays(1));
    }
    @Test void anonymousAndOtherRolesNeverInvokePythonOrChart(){
        for(String role:List.of("USER","OPERATOR")){auth(role);assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);}
        SecurityContextHolder.clearContext();assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(python,workspace);
    }
    @Test void grantDeniedAndRevokedSessionCannotReuseInterpretation(){
        controller.turn(request(0),session);
        when(policy.require(anyString(),anyString(),any(),any())).thenThrow(new AccessDeniedException("no current grant"));
        assertThatThrownBy(()->controller.turn(request(1),session)).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getAttribute("I01_COUNT")).isNull();verify(python,times(1)).interpret(anyMap());
    }
    @Test void staleRevisionAndChangedScopeFailClosed(){
        controller.turn(request(0),session);assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);
        when(policy.require(anyString(),anyString(),any(),any())).thenReturn(new Emp3Policy.Scope(1,null,Set.of(org,"OTHER"),false,false));
        assertThatThrownBy(()->controller.turn(request(1),session)).isInstanceOf(ResponseStatusException.class);
        assertThat(session.getAttribute("I01_COUNT")).isNull();verify(python,times(1)).interpret(anyMap());
    }
    @Test void malformedOrForgedInterpretationNeverExecutesChart(){
        for(String field:List.of("requestId","dataset","candidateVersion","gate_allowed","budget_used","extra")){
            doAnswer(call->{var a=answer(call.getArgument(0));a.put(field,field.equals("gate_allowed")?true:field.equals("budget_used")?999:"forged");return mapper.valueToTree(a);}).when(python).interpret(anyMap());
            assertThatThrownBy(()->controller.turn(request(0),new MockHttpSession())).isInstanceOf(ResponseStatusException.class);
        }
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void fteWrongDateOrOtherIntentAreNotCountResults(){
        for(String field:List.of("measures","as_of","intent","operations")){
            doAnswer(call->{var a=answer(call.getArgument(0));a.put(field,field.equals("measures")?List.of("FTE"):field.equals("operations")?List.of("LIST"):"unsupported");return mapper.valueToTree(a);}).when(python).interpret(anyMap());
            assertThat(((Map<?,?>)controller.turn(request(0),new MockHttpSession()).getBody()).get("status")).isEqualTo("UNSUPPORTED");
        }verify(workspace,never()).chart(anyString(),any());
    }
    @Test void foreignOrganizationAndWrongChartNeverReturnCount(){
        doAnswer(call->{var a=answer(call.getArgument(0));a.put("organizations",List.of(Map.of("dataset",ds,"id","OTHER")));return mapper.valueToTree(a);}).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void pythonTimeoutOrFailureAndAuditFailureReturnNoCount(){
        doThrow(new ResponseStatusException(GATEWAY_TIMEOUT)).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);verify(workspace,never()).chart(anyString(),any());
        doAnswer(call->mapper.valueToTree(answer(call.getArgument(0)))).when(python).interpret(anyMap());
        when(workspace.chart(ds,at)).thenThrow(new ResponseStatusException(SERVICE_UNAVAILABLE,"mock mandatory audit failure"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void clarificationUsesExistingBudgetAndDoesNotQueryCount(){
        doAnswer(call->{var a=answer(call.getArgument(0));a.put("status","CLARIFICATION_REQUIRED");a.put("missing_required",List.of("measures"));return mapper.valueToTree(a);}).when(python).interpret(anyMap());
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(result.get("budget_used")).isEqualTo(1);assertThat(result.containsKey("headcount")).isFalse();
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void failedDependencyPreservesPriorTranscriptAndRevision(){
        controller.turn(request(0),session);
        var before=(EmpCountChatbot.State)session.getAttribute("I01_COUNT");
        var transcript=List.copyOf(before.messages);
        doThrow(new ResponseStatusException(GATEWAY_TIMEOUT)).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(1),session)).isInstanceOf(ResponseStatusException.class);
        var after=(EmpCountChatbot.State)session.getAttribute("I01_COUNT");
        assertThat(after.revision).isEqualTo(1);assertThat(after.messages).isEqualTo(transcript);
        verify(workspace,times(1)).chart(anyString(),any());
    }
}
