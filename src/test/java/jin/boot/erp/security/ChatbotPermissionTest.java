package jin.boot.erp.security;

import java.util.*;
import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.*;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.bind.annotation.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 실제 Security/관리 Controller/트랜잭션 proxy, 모의 JDBC. Oracle 접속 없음. */
class ChatbotPermissionTest {
 @Configuration(proxyBeanMethods=false) @EnableWebSecurity @EnableWebMvc @EnableTransactionManagement
 @Import({SecurityConfig.class,ChatbotUsePolicy.class,ChatbotSessions.class,ChatbotUseEvents.class,
  ChatbotPermissionAudit.class,ChatbotPermissionAdminService.class,ChatbotPermissionAdminController.class,
  CurrentUserController.class,PermissionEvents.class,Probe.class})
 static class Config {
  @Bean Store store(){return new Store();}
  @Bean JdbcTemplate jdbc(Store s){var db=mock(JdbcTemplate.class);s.configure(db);return db;}
  @Bean AccountRepository accounts(Store s){var repo=mock(AccountRepository.class);when(repo.findForPermissionUpdate(anyLong())).thenAnswer(c->{long id=c.getArgument(0);s.locks.add(id);if(s.demote)s.roles.put(1L,"USER");var a=new Account();a.setId(id);return Optional.of(a);});return repo;}
  @Bean PlatformTransactionManager transactionManager(Store s){return new Transactions(s);}
  @Bean UserDetailsService users(Store s){return name->User.withUsername(name).password("unused-fixture").roles(s.roles.get(Long.parseLong(name.substring(1)))).build();}
  @Bean jin.boot.erp.emp3.EmpCountChatbot chatbot(){return new jin.boot.erp.emp3.EmpCountChatbot(mock(jin.boot.erp.emp3.Emp3Service.class),mock(jin.boot.erp.emp3.Emp3Workspace.class),mock(jin.boot.erp.analytics.AnalyticsClient.class),true);}
  @Bean jin.boot.erp.emp3.Emp3EmployeeReport reports(){return mock(jin.boot.erp.emp3.Emp3EmployeeReport.class);}
 }
 @RestController static class Probe {
  @PostMapping({"/api/chatbot/probe","/api/chatbot/probe/reset"}) Map<String,Object> probe(){return Map.of("ok",true);}
 }
 static class Store {
  Map<Long,String> roles=new HashMap<>(Map.of(1L,"DEVELOPER",2L,"OPERATOR",3L,"USER",4L,"DEVELOPER"));
  Map<Long,Long> assignments=new HashMap<>();List<Map<String,Object>> receipts=new ArrayList<>();List<Long> locks=new ArrayList<>();
  boolean unavailable,auditFailure,writeFailure,demote,configured=true;long sequence=100;
  void configure(JdbcTemplate db){
   when(db.queryForList(anyString(),any(Object[].class))).thenAnswer(c->{String sql=c.getArgument(0);Object[] a=Arrays.copyOfRange(c.getArguments(),1,c.getArguments().length);
    if(unavailable)throw new org.springframework.dao.DataAccessResourceFailureException("mock unavailable");
    if(sql.equals(ChatbotUsePolicy.SQL)){long id=Long.parseLong(a[0].toString().substring(1));if(!roles.containsKey(id))return List.of();var row=new HashMap<String,Object>();row.put("ID",id);row.put("USERNAME","a"+id);row.put("ROLE",roles.get(id));row.put("MASTER_ID",configured?999L:null);row.put("ASSIGNMENT_ID",assignments.get(id));row.put("ACCESS_CHANGES",receipts.stream().filter(r->r.get("TARGET_ID").equals(id)).count());return List.of(row);}
    if(sql.startsWith("SELECT USERNAME FROM ACCOUNT")){long id=((Number)a[0]).longValue();return roles.containsKey(id)?List.of(Map.of("USERNAME","a"+id)):List.of();}
    if(sql.startsWith("SELECT ACTOR_ID,TARGET_ID,SUMMARY"))return receipts.stream().filter(r->r.get("KEY").equals(a[0])).toList();
    throw new AssertionError(sql);
   });
   when(db.queryForObject(eq("SELECT ACCOUNT_PERMISSION_SEQ.NEXTVAL FROM DUAL"),eq(Long.class))).thenAnswer(c->++sequence);
   when(db.update(anyString(),any(Object[].class))).thenAnswer(c->{String sql=c.getArgument(0);Object[] a=Arrays.copyOfRange(c.getArguments(),1,c.getArguments().length);
    if(sql.startsWith("INSERT INTO ACCOUNT_PERMISSION")){if(writeFailure)throw new org.springframework.dao.DataAccessResourceFailureException("mock write");assignments.put(((Number)a[1]).longValue(),((Number)a[0]).longValue());return 1;}
    if(sql.startsWith("DELETE FROM ACCOUNT_PERMISSION")){return assignments.remove(((Number)a[1]).longValue(),((Number)a[0]).longValue())?1:0;}
    if(sql.startsWith("INSERT INTO ERP_AUDIT_LOG")){if(auditFailure)throw new org.springframework.dao.DataAccessResourceFailureException("mock audit");receipts.add(Map.of("KEY",a[0],"ACTOR_ID",a[2],"TARGET_ID",a[3],"SUMMARY",a[5]));return 1;}
    throw new AssertionError(sql);
   });
  }
 }
 static class Transactions extends AbstractPlatformTransactionManager {
  static class Tx implements SmartTransactionObject {boolean rollback;public boolean isRollbackOnly(){return rollback;}}
  final Store s;final Tx tx=new Tx();boolean active;Map<Long,Long> before;List<Map<String,Object>> receipts;
  Transactions(Store s){this.s=s;}
  protected Object doGetTransaction(){return tx;}
  protected boolean isExistingTransaction(Object o){return active;}
  protected void doBegin(Object o,TransactionDefinition d){active=true;tx.rollback=false;before=new HashMap<>(s.assignments);receipts=new ArrayList<>(s.receipts);}
  protected void doSetRollbackOnly(DefaultTransactionStatus status){tx.rollback=true;}
  protected void doCommit(DefaultTransactionStatus status){}
  protected void doRollback(DefaultTransactionStatus status){s.assignments=new HashMap<>(before);s.receipts=new ArrayList<>(receipts);}
  protected void doCleanupAfterCompletion(Object o){active=false;}
 }
 AnnotationConfigWebApplicationContext context;Store s;ChatbotPermissionAdminService service;ChatbotUsePolicy policy;MockMvc mvc;
 @BeforeEach void setup(){context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());context.register(Config.class);context.refresh();s=context.getBean(Store.class);service=context.getBean(ChatbotPermissionAdminService.class);policy=context.getBean(ChatbotUsePolicy.class);mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();auth(1);}
 @AfterEach void close(){org.springframework.security.test.context.TestSecurityContextHolder.clearContext();SecurityContextHolder.clearContext();context.close();}
 void auth(long id){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated("a"+id,null,List.of(new SimpleGrantedAuthority("ROLE_"+s.roles.get(id)))));}
 ChatbotPermissionAdminService.Update input(long id,boolean enabled){return new ChatbotPermissionAdminService.Update(enabled,service.get(id).get("revision").toString(),UUID.randomUUID().toString());}
 @Test void usageMatrixNeverBypassesRoleOrGrant(){for(long id:List.of(1L,2L,3L)){auth(id);assertThatThrownBy(()->policy.require(new MockHttpSession())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);s.assignments.put(id,10L+id);if(id==3)assertThatThrownBy(()->policy.require(new MockHttpSession())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);else assertThat(policy.require(new MockHttpSession()).allowed()).isTrue();}}
 @Test void urlAndResetRequireCurrentDatabaseGrant()throws Exception{for(String path:List.of("/api/chatbot/probe","/api/chatbot/probe/reset")){mvc.perform(post(path).with(user("a1").roles("DEVELOPER")).with(csrf())).andExpect(status().isForbidden());s.assignments.put(1L,12L);mvc.perform(post(path).with(user("a1").roles("DEVELOPER")).with(csrf())).andExpect(status().isOk());s.assignments.clear();}s.assignments.put(3L,12L);mvc.perform(post("/api/chatbot/probe").with(user("a3").roles("USER")).with(csrf())).andExpect(status().isForbidden());}
 @Test void databaseFailureDeniesAndClearsOnlyChatbot()throws Exception{var session=new MockHttpSession();session.setAttribute("I01_COUNT","sensitive");session.setAttribute("workspace","keep");s.unavailable=true;assertThatThrownBy(()->policy.require(session)).hasMessageContaining("503");assertThat(session.getAttribute("I01_COUNT")).isNull();assertThat(session.getAttribute("workspace")).isEqualTo("keep");mvc.perform(post("/api/chatbot/probe").with(user("a1").roles("DEVELOPER")).with(csrf())).andExpect(status().isServiceUnavailable());}
 @Test void selfAndOtherDeveloperAndOperatorAreTargetsButUserIsNot(){for(long id:List.of(1L,2L,4L))assertThat(service.update(id,input(id,true)).get("enabled")).isEqualTo(true);assertThatThrownBy(()->service.get(3)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);assertThat(s.receipts).hasSize(3);assertThat(s.locks).containsSubsequence(1L,2L);}
 @Test void operatorsCannotManageAndStaleDeveloperRoleIsRejected(){auth(2);assertThatThrownBy(()->service.get(2)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);auth(1);s.roles.put(1L,"OPERATOR");assertThatThrownBy(()->service.get(2)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);}
 @Test void roleRecheckAfterLockPreventsMutation(){var request=input(2,true);s.demote=true;assertThatThrownBy(()->service.update(2,request)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);assertThat(s.assignments).isEmpty();assertThat(s.receipts).isEmpty();}
 @Test void staleRevisionAndChangedRequestIdPayloadConflict(){var first=input(2,true);service.update(2,first);assertThatThrownBy(()->service.update(2,new ChatbotPermissionAdminService.Update(false,first.revision(),UUID.randomUUID().toString()))).hasMessageContaining("409");assertThatThrownBy(()->service.update(2,new ChatbotPermissionAdminService.Update(false,first.revision(),first.requestId()))).hasMessageContaining("409");assertThat(s.receipts).hasSize(1);}
 @Test void replayedGrantCannotUndoLaterRevokeAndReplayedRevokeCannotUndoRegrant(){var grant=input(2,true);service.update(2,grant);var revoke=input(2,false);service.update(2,revoke);service.update(2,grant);assertThat(s.assignments).doesNotContainKey(2L);service.update(2,input(2,true));service.update(2,revoke);assertThat(s.assignments).containsKey(2L);assertThat(s.receipts).hasSize(3);}
 @Test void duplicateNoOpChangesAreAuditedAndSafe(){service.update(2,input(2,false));service.update(2,input(2,false));service.update(2,input(2,true));service.update(2,input(2,true));assertThat(s.assignments).hasSize(1);assertThat(s.receipts).hasSize(4);}
 @Test void auditFailureRollsBackGrantAndRevoke(){s.auditFailure=true;assertThatThrownBy(()->service.update(2,input(2,true))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.assignments).isEmpty();s.auditFailure=false;service.update(2,input(2,true));s.auditFailure=true;assertThatThrownBy(()->service.update(2,input(2,false))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.assignments).hasSize(1);assertThat(s.receipts).hasSize(1);}
 @Test void failedAssignmentProducesNoSuccessReceipt(){s.writeFailure=true;assertThatThrownBy(()->service.update(2,input(2,true))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.receipts).isEmpty();}
 @Test void afterCommitRevocationAndRegrantNeverRestoreConversation(){service.update(2,input(2,true));auth(2);var session=new MockHttpSession();policy.require(session);session.setAttribute("I01_COUNT","sensitive");session.setAttribute("workspace","keep");auth(1);s.auditFailure=true;assertThatThrownBy(()->service.update(2,input(2,false))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(session.getAttribute("I01_COUNT")).isEqualTo("sensitive");s.auditFailure=false;service.update(2,input(2,false));assertThat(session.getAttribute("I01_COUNT")).isNull();service.update(2,input(2,true));auth(2);policy.require(session);assertThat(session.getAttribute("I01_COUNT")).isNull();assertThat(session.getAttribute("workspace")).isEqualTo("keep");}
 @Test void missedEventStillRejectsOldRevision(){s.assignments.put(2L,1L);auth(2);var session=new MockHttpSession();policy.require(session);session.setAttribute("I01_COUNT","old");s.assignments.put(2L,2L);assertThatThrownBy(()->policy.require(session)).hasMessageContaining("409");assertThat(session.getAttribute("I01_COUNT")).isNull();policy.require(session);}
 @Test void conversationWithoutUsageRevisionCannotBeAdoptedByNewPermissionModel(){
  s.assignments.put(1L,1L);var session=new MockHttpSession();session.setAttribute("I01_COUNT","legacy-sensitive");session.setAttribute("workspace","keep");
  assertThatThrownBy(()->policy.require(session)).isInstanceOf(ChatbotUsePolicy.Invalidated.class);
  assertThat(session.getAttribute("I01_COUNT")).isNull();assertThat(session.getAttribute("workspace")).isEqualTo("keep");policy.require(session);
 }
 @Test void missedEventConflictReturnsExplicitClientInvalidation()throws Exception{
  var session=new MockHttpSession();s.assignments.put(1L,1L);policy.require(session);session.setAttribute("I01_COUNT","old");s.assignments.put(1L,2L);
  mvc.perform(post("/api/chatbot/probe").session(session).with(user("a1").roles("DEVELOPER")).with(csrf())).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CHATBOT_ACCESS_INVALIDATED"));assertThat(session.getAttribute("I01_COUNT")).isNull();
 }
 @Test void missingMasterIsVisibleAndCannotBeGranted(){s.configured=false;assertThat(service.get(2).get("configured")).isEqualTo(false);assertThatThrownBy(()->service.update(2,input(2,true))).hasMessageContaining("503");}
 @Test void managementRequiresCsrfAndOperatorIsDenied()throws Exception{mvc.perform(put("/api/admin/accounts/2/chatbot-permission").with(user("a1").roles("DEVELOPER")).contentType("application/json").content("{}")).andExpect(status().isForbidden());mvc.perform(get("/api/admin/accounts/2/chatbot-permission").with(user("a2").roles("OPERATOR"))).andExpect(status().isForbidden());}
 @Test void currentUserOnlyChatbotFailsClosedOnDatabaseOutage()throws Exception{s.unavailable=true;mvc.perform(get("/api/auth/me").with(user("a1").roles("DEVELOPER"))).andExpect(status().isOk()).andExpect(jsonPath("$.chatbotAllowed").value(false)).andExpect(jsonPath("$.role").value("DEVELOPER"));}
 @Test void auditRequiresCallerTransaction(){assertThatThrownBy(()->context.getBean(ChatbotPermissionAudit.class).append(1,2,true,null,1L,UUID.randomUUID().toString(),"a".repeat(64))).isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);}
 @Test void realChatbotEndpointsApplySecurityAndDirectResetChecks()throws Exception{
  for(long id:List.of(1L,2L,3L))for(boolean grant:List.of(false,true)){
   if(grant)s.assignments.put(id,10L+id);else s.assignments.remove(id);
   int expected=grant&&id!=3?200:403;String role=s.roles.get(id);
   mvc.perform(post("/api/chatbot/emp-count").with(user("a"+id).roles(role)).with(csrf()).contentType("application/json").content("{\"message\":\"질문\",\"revision\":0}")).andExpect(status().is(expected));
   mvc.perform(post("/api/chatbot/emp-count/reset").with(user("a"+id).roles(role)).with(csrf())).andExpect(status().is(expected));
  }
  auth(1);s.assignments.remove(1L);assertThatThrownBy(()->context.getBean(jin.boot.erp.emp3.EmpCountChatbot.class).reset(new MockHttpSession())).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
 }
}
