package jin.boot.erp.emp3;

import jin.boot.erp.analytics.AnalyticsClient;
import org.springframework.test.util.ReflectionTestUtils;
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
    jin.boot.erp.security.ChatbotUsePolicy usage;
    @BeforeEach void setup(){
        auth("DEVELOPER");when(service.policy()).thenReturn(policy);
        when(policy.require(eq(ds),eq("HR_PROFILE_READ"),eq(at),eq(at.plusDays(1)))).thenReturn(scope);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업 가상 팀1")));
        when(workspace.chart(ds,at)).thenReturn(Map.of("asOf",at,"organizations",List.of(Map.of("id",org,"label","영업 가상 팀1","headcount",77L)),"employees",List.of("must-not-leave-java")));
        doAnswer(call->mapper.valueToTree(answer(call.getArgument(0)))).when(python).interpret(anyMap());
        controller=new EmpCountChatbot(service,workspace,python,true);
        usage=mock(jin.boot.erp.security.ChatbotUsePolicy.class);
        when(usage.require(any())).thenReturn(new jin.boot.erp.security.ChatbotUsePolicy.Access(1,"server-user","DEVELOPER",213L,1L,true,"usage-A"));
        ReflectionTestUtils.setField(controller,"chatbotUse",usage);
    }
    void auth(String role){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("server-user",null,List.of(new SimpleGrantedAuthority("ROLE_"+role))));}
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    EmpCountChatbot.Request request(long revision){return new EmpCountChatbot.Request(ds,at,"질문",revision);}
    Map<String,Object> answer(Map<String,Object> payload){
        var answer=new HashMap<String,Object>();answer.putAll(Map.of("apiVersion",1,"requestId",payload.get("requestId"),"dataset",ds,"candidateVersion",payload.get("candidateVersion"),
                "status","ANALYSIS_READY","intent","EMP_COUNT","operations",List.of("COUNT"),"as_of",at.toString(),"measures",List.of("HEADCOUNT"),"message","fixture"));
        answer.putAll(Map.of("organizations",List.of(Map.of("dataset",ds,"id",org)),"missing_required",List.of(),"budget_used",1,"max_clarifications",3,"gate_allowed",false));return answer;
    }
    Emp3EmployeeReport reports(){
        var reports=mock(Emp3EmployeeReport.class);ReflectionTestUtils.setField(controller,"employeeReports",reports);
        doAnswer(call->{var value=answer(call.getArgument(0));value.put("intent","EMP_REPORT");value.put("operations",List.of("LIST"));value.put("measures",List.of());value.put("as_of",null);value.put("employee_query","김철수");var inputs=(List<?>)((Map<?,?>)call.getArgument(0)).get("messages");if(Set.of("모르겠음","다시").contains(inputs.getLast())){value.put("status","TARGET_UNRESOLVED");value.put("operations",List.of());}return mapper.valueToTree(value);}).when(python).interpret(anyMap());return reports;
    }
    Map<String,Object> employee(String id){return Map.of("id",id,"code","SYN-"+id,"name","김철수","organization","영업부");}
    @Test void personnelInformationUsesExplicitDateForListAndSelectedReport(){
        var reports=reports();var date=LocalDate.parse("2025-01-01");when(policy.require(ds,"HR_PROFILE_READ",date,date.plusDays(1))).thenReturn(scope);
        doAnswer(call->{var value=answer(call.getArgument(0));value.put("intent","EMP_REPORT");value.put("operations",List.of("LIST"));value.put("measures",List.of());value.put("as_of",date.toString());value.put("employee_query","");value.put("budget_used",0);var inputs=(List<?>)((Map<?,?>)call.getArgument(0)).get("messages");if("모르겠음".equals(inputs.getLast())){value.put("status","TARGET_UNRESOLVED");value.put("operations",List.of());}return mapper.valueToTree(value);}).when(python).interpret(anyMap());
        when(reports.candidates(ds,date,org,"")).thenReturn(List.of(employee("E1"),employee("E2")));when(reports.report(ds,date,"E1")).thenReturn(Map.of("employee",employee("E1"),"asOf",date.toString()));
        var listed=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"영업 가상 팀1 인원 정보, 2025-01-01",0),session).getBody();
        assertThat(listed.get("status")).isEqualTo("EMPLOYEE_LIST_RESULT");assertThat(listed.get("asOf")).isEqualTo(date);
        var retry=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"모르겠음",1),session).getBody();assertThat(retry.get("asOf")).isEqualTo(date);
        var selected=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"직원 선택",2,"E1"),session).getBody();assertThat(selected.get("status")).isEqualTo("EMPLOYEE_REPORT_RESULT");
        verify(reports).report(ds,date,"E1");verify(reports,never()).report(ds,at,"E1");verify(python,times(2)).interpret(anyMap());
        controller.reset(session);controller.turn(new EmpCountChatbot.Request(ds,at,"영업 가상 팀1 인원 정보, 2025-01-01",0),session);
        when(policy.require(ds,"HR_PROFILE_READ",date,date.plusDays(1))).thenThrow(new AccessDeniedException("Historical grant revoked"));
        assertThatThrownBy(()->controller.turn(new EmpCountChatbot.Request(ds,at,"직원 선택",1,"E1"),session)).isInstanceOf(AccessDeniedException.class);assertThat(session.getAttribute("I01_COUNT")).isNull();verify(reports,times(1)).report(ds,date,"E1");
    }
    void lookup(String intent,String query,boolean organization,List<String> period){
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("intent",intent);v.put("operations",List.of("LIST"));v.put("measures",List.of());v.put("employee_query",query);v.put("as_of",null);v.put("budget_used",0);if(!organization)v.put("organizations",List.of());if(period!=null)v.put("query_period",period);return mapper.valueToTree(v);}).when(python).interpret(anyMap());
    }
    @Test void explicitRosterRemainsAListEvenForOneEmployeeAndSelectionReusesReport(){
        var r=reports();lookup("EMP_LIST","",true,null);when(r.candidates(ds,at,org,"")).thenReturn(List.of(employee("E1")));when(r.report(ds,at,"E1")).thenReturn(Map.of("employee",employee("E1")));
        assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("status")).isEqualTo("EMPLOYEE_LIST_RESULT");verify(r,never()).report(anyString(),any(),anyString());
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"직원 선택",1,"E1"),session).getBody()).get("status")).isEqualTo("EMPLOYEE_REPORT_RESULT");verify(r).report(ds,at,"E1");
    }
    @Test void naturalQuestionDuringEmployeeSelectionSwitchesTargetWithoutSelectionPenalty(){
        var r=reports();when(r.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1"),employee("E2")));controller.turn(request(0),session);
        lookup("EMP_REPORT","E3",false,null);when(r.candidates(ds,at,"","E3")).thenReturn(List.of(employee("E3")));when(r.report(ds,at,"E3")).thenReturn(Map.of("employee",employee("E3")));
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"E3 직원 정보",1),session).getBody()).get("status")).isEqualTo("EMPLOYEE_REPORT_RESULT");verify(r).report(ds,at,"E3");verify(python,times(2)).interpret(anyMap());
    }
    @Test void confirmedEmployeeFollowupKeepsServerTargetAndExplicitPeriod(){
        var r=reports();var from=LocalDate.parse("2025-01-01");var to=LocalDate.parse("2025-04-01");
        lookup("EMP_REPORT","SYN-E1",false,List.of(from.toString(),to.toString()));when(r.candidates(ds,at,"","SYN-E1")).thenReturn(List.of(employee("E1")));when(r.reportWindow(ds,at,"E1",from,to)).thenReturn(Map.of("employee",employee("E1")));
        controller.turn(request(0),session);
        lookup("EMP_TREND","@CURRENT",false,null);when(r.candidates(ds,at,"","E1")).thenReturn(List.of(employee("E1")));when(r.analysis(ds,at,"E1","",from,to,true)).thenReturn(Map.of("frames",List.of(),"complete",true));
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"이 직원의 평가 추세",1),session).getBody()).get("status")).isEqualTo("EMP3_ANALYSIS_RESULT");verify(r).analysis(ds,at,"E1","",from,to,true);
        controller.reset(session);assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("status")).isEqualTo("TARGET_UNRESOLVED");verify(r,times(1)).analysis(anyString(),any(),anyString(),anyString(),any(),any(),anyBoolean());
    }
    @Test void missingExplicitEmployeeDoesNotExpandAndCannotReusePreviousEmployee(){
        var r=reports();when(r.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1")));when(r.report(ds,at,"E1")).thenReturn(Map.of("employee",employee("E1")));controller.turn(request(0),session);
        lookup("EMP_REPORT","SYN-INVALID",false,null);when(r.candidates(ds,at,"","SYN-INVALID")).thenReturn(List.of());
        var empty=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"SYN-INVALID 직원 정보",1),session).getBody();assertThat(empty.get("employees")).isEqualTo(List.of());
        lookup("EMP_TREND","@CURRENT",false,null);assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"이 직원의 평가 추세",2),session).getBody()).get("status")).isEqualTo("TARGET_UNRESOLVED");verify(r,never()).analysis(anyString(),any(),anyString(),anyString(),any(),any(),anyBoolean());
    }
    @Test void departmentStatisticsReuseScopedAnalysisAndDoNotKeepPriorEmployee(){
        var r=reports();lookup("DEPT_STATS","",true,null);when(r.analysis(ds,at,"",org,at.withDayOfYear(1),at.plusDays(1),false)).thenReturn(Map.of("frames",List.of(),"complete",true));
        assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("status")).isEqualTo("EMP3_ANALYSIS_RESULT");verify(r).analysis(ds,at,"",org,at.withDayOfYear(1),at.plusDays(1),false);
        lookup("EMP_TREND","@CURRENT",false,null);assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"이 직원의 평가 추세",1),session).getBody()).get("status")).isEqualTo("TARGET_UNRESOLVED");
    }
    @Test void departmentPerformanceReusesExistingReportWindowWithoutCount(){
        var r=reports();lookup("DEPT_PERFORMANCE","",true,List.of("2025-01-01","2026-01-01"));
        when(r.performance(ds,at,org,at.withDayOfYear(1),at.plusDays(1))).thenReturn(Map.of("performance",true,"frames",List.of(),"complete",true));
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();
        assertThat(result.get("status")).isEqualTo("EMP3_ANALYSIS_RESULT");
        verify(r).performance(ds,at,org,at.withDayOfYear(1),at.plusDays(1));
        verify(r,never()).candidates(anyString(),any(),anyString(),anyString());
    }
    @Test void springLogoutInvalidatesConfirmedSensitiveConversationAndNewSessionCannotResume(){
        var r=reports();when(r.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1")));when(r.report(ds,at,"E1")).thenReturn(Map.of("employee",employee("E1")));controller.turn(request(0),session);
        var logout=new org.springframework.mock.web.MockHttpServletRequest("POST","/logout");logout.setSession(session);
        new org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler().logout(logout,new org.springframework.mock.web.MockHttpServletResponse(),SecurityContextHolder.getContext().getAuthentication());
        assertThat(session.isInvalid()).isTrue();assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThatThrownBy(()->controller.turn(request(0),new MockHttpSession())).isInstanceOf(AccessDeniedException.class);
        auth("DEVELOPER");lookup("EMP_TREND","@CURRENT",false,null);assertThat(((Map<?,?>)controller.turn(request(0),new MockHttpSession()).getBody()).get("status")).isEqualTo("TARGET_UNRESOLVED");verify(r,never()).analysis(anyString(),any(),anyString(),anyString(),any(),any(),anyBoolean());
    }
    @Test void explicitDepartmentOverridesOldDepartmentReference(){
        var r=reports();var full=new Emp3Policy.Scope(1,null,Set.of(org,"PLAN"),false,false);when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenReturn(full);when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업부"),Map.of("ID","PLAN","NAME","기획실")));
        lookup("DEPT_STATS","",true,null);when(r.analysis(eq(ds),eq(at),eq(""),anyString(),any(),any(),eq(false))).thenReturn(Map.of("frames",List.of(),"complete",true));controller.turn(request(0),session);
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("intent","DEPT_STATS");v.put("operations",List.of("LIST"));v.put("measures",List.of());v.put("employee_query","@CURRENT");v.put("organizations",List.of(Map.of("dataset",ds,"id","PLAN")));return mapper.valueToTree(v);}).when(python).interpret(anyMap());
        controller.turn(new EmpCountChatbot.Request(ds,at,"기획실의 평가 통계",1),session);verify(r).analysis(ds,at,"","PLAN",at.withDayOfYear(1),at.plusDays(1),false);
    }
    @Test void invalidLookupPeriodFailsBeforeEmployeeRead(){
        var r=reports();lookup("EMP_REPORT","E1",false,List.of("2025-04-01","2025-01-01"));assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(IllegalArgumentException.class);verifyNoInteractions(r);
    }
    @Test void employeeSingleMatchReturnsReportAndDoesNotSendStaffToPython(){
        var reports=reports();when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1")));
        when(reports.report(ds,at,"E1")).thenReturn(Map.of("employee",employee("E1")));
        var response=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(response.get("status")).isEqualTo("EMPLOYEE_REPORT_RESULT");
        verify(python).interpret(argThat(p->!p.containsKey("employees")));verify(reports).report(ds,at,"E1");
    }
    @Test void duplicateNamesRequireScopedSelectionAndRejectForgedId(){
        var reports=reports();var choices=List.of(employee("E1"),employee("E2"));when(reports.candidates(ds,at,org,"김철수")).thenReturn(choices);
        var response=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(response.get("status")).isEqualTo("EMPLOYEE_LIST_RESULT");verify(reports,never()).report(anyString(),any(),anyString());
        assertThatThrownBy(()->controller.turn(new EmpCountChatbot.Request(ds,at,"선택",1,"OTHER"),session)).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void selectedEmployeeIsRecheckedAndReportedWithoutAnotherNluQuestion(){
        var reports=reports();when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1"),employee("E2")));
        controller.turn(request(0),session);when(reports.report(ds,at,"E2")).thenReturn(Map.of("employee",employee("E2")));
        var response=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"선택",1,"E2"),session).getBody();assertThat(response.get("status")).isEqualTo("EMPLOYEE_REPORT_RESULT");verify(python,times(1)).interpret(anyMap());verify(reports).report(ds,at,"E2");
    }
    @Test void employeeCandidateChangeAndAuditFailureNeverReturnReport(){
        var reports=reports();when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1"),employee("E2")),List.of(employee("E1")));
        controller.turn(request(0),session);assertThatThrownBy(()->controller.turn(new EmpCountChatbot.Request(ds,at,"선택",1,"E2"),session)).isInstanceOf(ResponseStatusException.class);verify(reports,never()).report(anyString(),any(),anyString());
        when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1")));when(reports.report(ds,at,"E1")).thenThrow(new ResponseStatusException(SERVICE_UNAVAILABLE,"Audit failed"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void employeeSelectionSharesThreeQuestionBudgetAndCannotResumeAfterLimit(){
        var reports=reports();when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of(employee("E1"),employee("E2")));
        controller.turn(request(0),session);
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"모르겠음",1),session).getBody()).get("status")).isEqualTo("EMPLOYEE_LIST_RESULT");
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"다시",2),session).getBody()).get("status")).isEqualTo("CLARIFICATION_LIMIT");
        assertThat(((Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"SYN-E1",3),session).getBody()).get("status")).isEqualTo("CLARIFICATION_LIMIT");
        verify(reports,never()).report(anyString(),any(),anyString());verify(python,times(3)).interpret(anyMap());
    }
    @Test void noEmployeeReturnsEmptyListWithoutInventingStaff(){
        var reports=reports();when(reports.candidates(ds,at,org,"김철수")).thenReturn(List.of());var response=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(response.get("employees")).isEqualTo(List.of());verify(reports,never()).report(anyString(),any(),anyString());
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
    @Test void resetRejectsAnonymousAndOtherRolesAndClearsOnlySensitiveChatbotState(){
        session.setAttribute("I01_COUNT","sensitive");session.setAttribute("workspace","preserve");
        for(String role:List.of("USER")){
            auth(role);assertThatThrownBy(()->controller.reset(session)).isInstanceOf(AccessDeniedException.class);
            assertThat(session.getAttribute("I01_COUNT")).isNull();assertThat(session.getAttribute("workspace")).isEqualTo("preserve");
        }
        SecurityContextHolder.clearContext();
        assertThatThrownBy(()->controller.reset(session)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(service,workspace,python);
    }
    @Test void onlyScopedChartHeadcountLeavesJavaAndPythonGetsNoStaff(){
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();assertThat(result.get("headcount")).isEqualTo(77L);
        assertThat(result.keySet()).hasSize(7);assertThat(result.toString()).doesNotContain("must-not-leave-java");
        verify(python).interpret(argThat(p->p.keySet().equals(Set.of("requestId","dataset","businessDate","defaultAsOf","candidateVersion","organizations","messages"))));
        verify(policy,atLeast(3)).require(ds,"HR_PROFILE_READ",at,at.plusDays(1));
    }
    @Test void anonymousAndOtherRolesNeverInvokePythonOrChart(){
        for(String role:List.of("USER")){auth(role);assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);}
        SecurityContextHolder.clearContext();assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(python,workspace);
    }
    @Test void operatorCanResetAndQueryWithinGrantedScope(){
        auth("OPERATOR");
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();
        assertThat(result.get("status")).isEqualTo("COUNT_RESULT");
        assertThat(result.get("headcount")).isEqualTo(77L);
        verify(policy,atLeast(3)).require(ds,"HR_PROFILE_READ",at,at.plusDays(1));

        var reset=controller.reset(session);
        assertThat(((Map<?,?>)reset.getBody()).get("revision")).isEqualTo(0);
        assertThat(session.getAttribute("I01_COUNT")).isNull();
    }

    @Test void operatorWithoutEmp3GrantCannotQueryOrCallPython(){
        auth("OPERATOR");
        when(policy.require(anyString(),anyString(),any(),any()))
                .thenThrow(new AccessDeniedException("No EMP3 grant"));
        assertThatThrownBy(()->controller.turn(request(0),session))
                .isInstanceOf(AccessDeniedException.class);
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
    @Test void readyWithoutIntentIsContractFailureNotUnsupportedWork(){
        for(Object intent:Arrays.asList(null,"")){
            doAnswer(call->{var value=answer(call.getArgument(0));value.put("intent",intent);return mapper.valueToTree(value);}).when(python).interpret(anyMap());
            assertThatThrownBy(()->controller.turn(request(0),new MockHttpSession()))
                    .isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode()).isEqualTo(BAD_GATEWAY));
        }
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void fragmentedCountContractExecutesOnlyAfterExplicitIntentAndDate(){
        var sales="SALES";var salesScope=new Emp3Policy.Scope(1,null,Set.of(sales),false,false);
        when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenReturn(salesScope);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",sales,"NAME","영업 (가상)")));
        when(workspace.chart(ds,at)).thenReturn(Map.of("asOf",at,"organizations",List.of(Map.of("id",sales,"label","영업 (가상)","headcount",77L)),"employees",List.of()));
        doAnswer(call->{Map<String,Object> payload=call.getArgument(0);int phase=((List<?>)payload.get("messages")).size();var value=answer(payload);
            value.put("organizations",List.of(Map.of("dataset",ds,"id",sales)));value.put("budget_used",phase==1?1:2);
            if(phase<3){value.put("status","CLARIFICATION_REQUIRED");value.put("as_of",null);value.put("missing_required",List.of(phase==1?"operations":"as_of"));}
            if(phase==1){value.put("intent",null);value.put("operations",List.of());value.put("measures",List.of());}
            return mapper.valueToTree(value);
        }).when(python).interpret(anyMap());
        var first=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"영업 (가상) (SALES)",0),session).getBody();
        assertThat(first.get("status")).isEqualTo("CLARIFICATION_REQUIRED");verify(workspace,never()).chart(anyString(),any());
        var second=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"직접 소속 인원",1),session).getBody();
        assertThat(second.get("status")).isEqualTo("CLARIFICATION_REQUIRED");verify(workspace,never()).chart(anyString(),any());
        var result=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"2025-12-31",2),session).getBody();
        assertThat(result.get("status")).isEqualTo("COUNT_RESULT");assertThat(result.get("headcount")).isEqualTo(77L);assertThat(result.get("asOf")).isEqualTo(at);
        verify(workspace,times(1)).chart(ds,at);
    }
    @Test void screenDateIsSentSeparatelyFromRelativeDateClock() {
        controller.turn(request(0),session);
        verify(python).interpret(argThat(p->at.toString().equals(p.get("defaultAsOf"))
                && LocalDate.now(ZoneId.of("Asia/Seoul")).toString().equals(p.get("businessDate"))));
    }
    @Test void explicitCountDateUsesItsOwnAuthorizationChartAndResultDate() {
        var date=LocalDate.parse("2023-12-31");
        when(policy.require(ds,"HR_PROFILE_READ",date,date.plusDays(1))).thenReturn(scope);
        when(workspace.chart(ds,date)).thenReturn(Map.of("asOf",date,"organizations",List.of(Map.of("id",org,"label","영업 가상 팀1","headcount",3L))));
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("as_of",date.toString());return mapper.valueToTree(v);}).when(python).interpret(anyMap());
        var result=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,at,"2023-12-31 기준 영업 가상 팀1 직원 수",0),session).getBody();
        assertThat(result.get("status")).isEqualTo("COUNT_RESULT");assertThat(result.get("asOf")).isEqualTo(date);assertThat(result.get("headcount")).isEqualTo(3L);
        verify(workspace,never()).chart(ds,at);verify(policy,atLeast(2)).require(ds,"HR_PROFILE_READ",date,date.plusDays(1));
        controller.reset(session);when(policy.require(ds,"HR_PROFILE_READ",date,date.plusDays(1))).thenThrow(new AccessDeniedException("Period denied"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        verify(workspace,times(1)).chart(ds,date);
    }
    @Test void salaryComparisonUsesDedicatedContractAndRechecksPermission(){
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("intent","DEPT_SALARY_AVG");v.put("organizations",List.of());v.put("operations",List.of("AVERAGE"));v.put("measures",List.of("ANNUAL_BASE"));return mapper.valueToTree(v);}).when(python).interpret(anyMap());
        when(policy.require(ds,"COMPENSATION_READ",at,at.plusDays(1))).thenReturn(scope);
        when(workspace.salaryComparison(ds,at)).thenReturn(Map.of("dataset",ds,"asOf",at,"organizations",List.of(),"currency","KRW"));
        assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("status")).isEqualTo("DEPT_SALARY_RESULT");
        verify(workspace).salaryComparison(ds,at);verify(workspace,never()).chart(anyString(),any());
        when(policy.require(ds,"COMPENSATION_READ",at,at.plusDays(1))).thenThrow(new AccessDeniedException("revoked"));
        assertThatThrownBy(()->controller.turn(request(1),session)).isInstanceOf(AccessDeniedException.class);assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void salaryComparisonOutsideAllowedPeriodNeverReadsCompensation(){
        var historical=LocalDate.of(2020,12,31);
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("intent","DEPT_SALARY_AVG");v.put("organizations",List.of());v.put("operations",List.of("AVERAGE"));v.put("measures",List.of("ANNUAL_BASE"));v.put("as_of",historical.toString());return mapper.valueToTree(v);}).when(python).interpret(anyMap());
        when(policy.require(ds,"HR_PROFILE_READ",historical,historical.plusDays(1))).thenThrow(new AccessDeniedException("period denied"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);verify(workspace,never()).salaryComparison(anyString(),any());assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    void departmentHeadcount(LocalDate date) {
        doAnswer(call->{var v=answer(call.getArgument(0));v.put("intent","DEPT_HEADCOUNT");v.put("organizations",List.of());v.put("as_of",date.toString());return mapper.valueToTree(v);}).when(python).interpret(anyMap());
    }
    @Test void departmentTableOnlyReturnsAuthorizedActiveDepartmentsAndDirectCounts() {
        var allowed=new Emp3Policy.Scope(1,null,Set.of(org,"FIN","TEAM"),false,false);
        when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenReturn(allowed);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업부"),Map.of("ID","FIN","NAME","회계부"),Map.of("ID","TEAM","NAME","하위 팀")));
        when(workspace.chart(ds,at)).thenReturn(Map.of("dataset",ds,"asOf",at,"organizations",List.of(
                Map.of("id",org,"label","영업부","subtitle","DEPARTMENT","headcount",7L,"totalHeadcount",99L),
                Map.of("id","FIN","label","회계부","subtitle","DEPARTMENT","headcount",0L),
                Map.of("id","TEAM","label","하위 팀","subtitle","TEAM","headcount",8L),
                Map.of("id","PRIVATE","label","PRIVATE_DEPARTMENT","subtitle","DEPARTMENT","headcount",91L)),"employees",List.of("PRIVATE_EMPLOYEE")));
        departmentHeadcount(at);var result=(Map<?,?>)controller.turn(request(0),session).getBody();
        assertThat(result.get("status")).isEqualTo("DEPT_COUNT_RESULT");assertThat(result.get("asOf")).isEqualTo(at);
        assertThat((List<?>)result.get("organizations")).hasSize(2);
        assertThat(result.toString()).contains("headcount=7","headcount=0","AUTHORIZED").doesNotContain("99","PRIVATE","totalHeadcount","TEAM");
        assertThat(result.get("includeDescendants")).isEqualTo(false);verify(workspace).chart(ds,at);
    }
    @Test void departmentTableRequiresHistoricalPeriodAndRechecksRevocationAfterChart() {
        var historical=LocalDate.of(2020,1,1);departmentHeadcount(historical);
        when(policy.require(ds,"HR_PROFILE_READ",historical,historical.plusDays(1))).thenThrow(new AccessDeniedException("Period denied"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);verify(workspace,never()).chart(anyString(),any());
        departmentHeadcount(at);when(workspace.chart(ds,at)).thenReturn(Map.of("dataset",ds,"asOf",at,"organizations",List.of()));
        when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenReturn(scope,scope,scope).thenThrow(new AccessDeniedException("Revoked"));
        assertThatThrownBy(()->controller.turn(request(0),new MockHttpSession())).isInstanceOf(AccessDeniedException.class);verify(workspace).chart(ds,at);
    }
    @Test void departmentTableRejectsForeignDatasetAndAuditFailure() {
        departmentHeadcount(at);when(workspace.chart(ds,at)).thenReturn(Map.of("dataset","OTHER","asOf",at,"organizations",List.of()));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);
        when(workspace.chart(ds,at)).thenThrow(new IllegalStateException("Audit unavailable"));
        assertThatThrownBy(()->controller.turn(request(0),new MockHttpSession())).isInstanceOf(IllegalStateException.class);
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
    Map<String,Object> listAnswer(Map<String,Object> payload,List<Map<String,String>> selected){
        var value=answer(payload);value.put("intent","DEPT_LIST");value.put("operations",List.of("LIST"));
        value.put("measures",List.of());value.put("organizations",selected);value.put("as_of",null);
        value.put("budget_used",0);return value;
    }
    void listInterpretation(List<Map<String,String>> selected){
        doAnswer(call->mapper.valueToTree(listAnswer(call.getArgument(0),selected))).when(python).interpret(anyMap());
    }
    @Test void departmentListUsesOnlyCurrentAuthorizedRowsAndNoCountMetrics(){
        var wider=new Emp3Policy.Scope(1,null,Set.of(org,"FIN"),false,false);
        when(policy.require(eq(ds),eq("HR_PROFILE_READ"),eq(at),eq(at.plusDays(1)))).thenReturn(wider);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업부","KIND","TEAM"),Map.of("ID","FIN","NAME","재무부")));
        listInterpretation(List.of());
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();
        assertThat(result.get("status")).isEqualTo("DEPT_LIST_RESULT");assertThat(result.get("asOf")).isEqualTo(at);
        assertThat(result.get("organizations")).isEqualTo(List.of(Map.of("id",org,"name","영업부"),Map.of("id","FIN","name","재무부")));
        assertThat(result.get("organizationScope")).isEqualTo("AUTHORIZED");assertThat(result.get("complete")).isEqualTo(true);
        for(String key:List.of("headcount","employees","salary"))assertThat(result.containsKey(key)).isFalse();
        verify(workspace,times(2)).rows(ds,"org",at);verify(workspace,never()).chart(anyString(),any());
        verify(policy,atLeast(3)).require(ds,"HR_PROFILE_READ",at,at.plusDays(1));
    }
    @Test void namedOrganizationListReturnsOnlySelectedIdNotAuthorizedDescendants(){
        var wider=new Emp3Policy.Scope(1,null,Set.of(org,"CHILD"),false,false);
        when(policy.require(anyString(),anyString(),any(),any())).thenReturn(wider);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","동명조직"),Map.of("ID","CHILD","NAME","동명조직")));
        listInterpretation(List.of(Map.of("dataset",ds,"id",org)));
        var result=(Map<?,?>)controller.turn(request(0),session).getBody();
        assertThat(result.get("organizations")).isEqualTo(List.of(Map.of("id",org,"name","동명조직")));
        assertThat(result.get("organizationScope")).isEqualTo("SELECTED");assertThat(result.get("includeDescendants")).isEqualTo(false);
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void manipulatedListIdsDatasetsAndCandidateVersionsAreRejected(){
        listInterpretation(List.of(Map.of("dataset",ds,"id","FORBIDDEN")));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        listInterpretation(List.of(Map.of("dataset","OTHER","id",org)));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);
        doAnswer(call->{var value=listAnswer(call.getArgument(0),List.of());value.put("candidateVersion","forged");return mapper.valueToTree(value);}).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);
        verify(workspace,never()).chart(anyString(),any());assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void revokedListSessionCannotReusePriorInterpretation(){
        listInterpretation(List.of());controller.turn(request(0),session);
        when(policy.require(anyString(),anyString(),any(),any())).thenThrow(new AccessDeniedException("revoked"));
        assertThatThrownBy(()->controller.turn(request(1),session)).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getAttribute("I01_COUNT")).isNull();verify(python,times(1)).interpret(anyMap());
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void listReadAuditFailureAndPageOverflowReturnNoPartialList(){
        listInterpretation(List.of());
        for(var status:List.of(SERVICE_UNAVAILABLE,UNPROCESSABLE_ENTITY)){
            doReturn(List.of(Map.of("ID",org,"NAME","영업 가상 팀1")))
                    .doThrow(new ResponseStatusException(status,"fixture audit/limit")).when(workspace).rows(ds,"org",at);
            assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode()).isEqualTo(status));
            assertThat(session.getAttribute("I01_COUNT")).isNull();
        }
        verify(workspace,never()).chart(anyString(),any());
    }
    @Test void listReauthorizesAfterAuditedReadAndRejectsChangedCandidates(){
        listInterpretation(List.of());
        when(policy.require(eq(ds),eq("HR_PROFILE_READ"),eq(at),eq(at.plusDays(1)))).thenReturn(scope,scope)
                .thenThrow(new AccessDeniedException("revoked during read"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        doReturn(scope).when(policy).require(anyString(),anyString(),any(),any());
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID",org,"NAME","영업 가상 팀1")))
                .thenReturn(List.of(Map.of("ID",org,"NAME","변경된 조직")));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode()).isEqualTo(CONFLICT));
        assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void usageDenialBlocksDirectControllerAndResetWithoutCallingBusiness(){
        doThrow(new AccessDeniedException("usage revoked")).when(usage).require(any());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(()->controller.reset(session)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(workspace,python);verify(service,never()).policy();
    }
    @Test void accountingOnlyMockKeepsDataScopeIndependentOfChatbotUsage(){
        var accounting=new Emp3Policy.Scope(1,null,Set.of("ACCOUNTING"),false,false);
        when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenReturn(accounting);
        when(workspace.rows(ds,"org",at)).thenReturn(List.of(Map.of("ID","ACCOUNTING","NAME","회계부")));
        when(workspace.chart(ds,at)).thenReturn(Map.of("asOf",at,"organizations",List.of(Map.of("id","ACCOUNTING","label","회계부","headcount",4L)),"employees",List.of()));
        doAnswer(call->{var a=answer(call.getArgument(0));a.put("organizations",List.of(Map.of("dataset",ds,"id","ACCOUNTING")));return mapper.valueToTree(a);}).when(python).interpret(anyMap());
        assertThat(((Map<?,?>)controller.turn(request(0),session).getBody()).get("headcount")).isEqualTo(4L);
        controller.reset(session);
        doAnswer(call->{var a=answer(call.getArgument(0));a.put("organizations",List.of(Map.of("dataset",ds,"id","OTHER")));return mapper.valueToTree(a);}).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        verify(workspace,times(1)).chart(ds,at);
        when(policy.require(ds,"HR_PROFILE_READ",at,at.plusDays(1))).thenThrow(new AccessDeniedException("period revoked"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
    }
    @Test void usageRevokeOrRegrantBeforeResponseDiscardsComputedResult(){
        var before=new jin.boot.erp.security.ChatbotUsePolicy.Access(1,"server-user","DEVELOPER",213L,1L,true,"A");
        var after=new jin.boot.erp.security.ChatbotUsePolicy.Access(1,"server-user","DEVELOPER",213L,2L,true,"B");
        when(usage.require(any())).thenReturn(before,before,after);
        assertThatThrownBy(()->controller.turn(request(0),session)).hasMessageContaining("409");
        assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void usageRevocationDuringQueryNeverReturnsSensitiveResult(){
        var before=new jin.boot.erp.security.ChatbotUsePolicy.Access(1,"server-user","DEVELOPER",213L,1L,true,"A");
        when(usage.require(any())).thenReturn(before,before).thenThrow(new AccessDeniedException("revoked"));
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(AccessDeniedException.class);
        assertThat(session.getAttribute("I01_COUNT")).isNull();
    }
    @Test void listMissingDateClarifiesAndExplicitConflictingDateIsRejected(){
        listInterpretation(List.of());
        var clarification=(Map<?,?>)controller.turn(new EmpCountChatbot.Request(ds,null,"부서 목록 보여줘",0),session).getBody();
        assertThat(clarification.get("status")).isEqualTo("CLARIFICATION_REQUIRED");verifyNoInteractions(workspace,python);
        doAnswer(call->{var value=listAnswer(call.getArgument(0),List.of());value.put("as_of","2026-01-01");return mapper.valueToTree(value);}).when(python).interpret(anyMap());
        assertThatThrownBy(()->controller.turn(request(0),session)).isInstanceOf(ResponseStatusException.class);
        verify(workspace,never()).chart(anyString(),any());
    }

}
