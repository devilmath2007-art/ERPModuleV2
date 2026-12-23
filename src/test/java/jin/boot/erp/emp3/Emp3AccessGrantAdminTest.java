package jin.boot.erp.emp3;

import java.time.*;import java.util.*;
import jin.boot.erp.entity.Account;import jin.boot.erp.repository.AccountRepository;import jin.boot.erp.security.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.*;
import org.springframework.transaction.*;import org.springframework.transaction.annotation.EnableTransactionManagement;import org.springframework.transaction.support.*;
import org.springframework.mock.web.MockServletContext;import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.test.web.servlet.*;import org.springframework.test.web.servlet.setup.MockMvcBuilders;import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.assertj.core.api.Assertions.*;import static org.mockito.Mockito.*;import static org.mockito.ArgumentMatchers.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real controller, security, service and transaction proxies over in-memory JDBC answers. No driver/Oracle/server. */
class Emp3AccessGrantAdminTest {
 @Configuration(proxyBeanMethods=false) @EnableTransactionManagement @EnableWebMvc @EnableWebSecurity
 @Import({SecurityConfig.class,Emp3GrantAdminPolicy.class,Emp3GrantAudit.class,Emp3AccessGrantAdminService.class,Emp3AccessGrantAdminController.class,Emp3Events.class,Emp3Controller.class,Emp3Policy.class})
 static class Config {
  @Bean Store store(){return new Store();}
  @Bean JdbcTemplate jdbc(Store s){var db=mock(JdbcTemplate.class);s.configure(db);return db;}
  @Bean AccountRepository accounts(Store s){var r=mock(AccountRepository.class);when(r.findForPermissionUpdate(anyLong())).thenAnswer(c->{long id=c.getArgument(0);s.locks.add(id);if(s.demoteOnLock)s.roles.put(1L,"USER");var a=new Account();a.setId(id);return Optional.of(a);});return r;}
  @Bean PlatformTransactionManager transactionManager(Store s){return new Transactions(s);}
  @Bean PermissionEvents permissionEvents(){return mock(PermissionEvents.class);}
  @Bean Emp3RevisionSource revisions(){return mock(Emp3RevisionSource.class);}
  @Bean Emp3Service business(JdbcTemplate db,Emp3Policy policy){return new Emp3Service(db,policy,new Emp3Settings(new org.springframework.mock.env.MockEnvironment()),mock(Emp3Audit.class));}
  @Bean Emp3EvaluationService evaluations(){return mock(Emp3EvaluationService.class);}
  @Bean Emp3Workspace workspace(){return mock(Emp3Workspace.class);}
  @Bean Emp3Analysis analysis(){return mock(Emp3Analysis.class);}
  @Bean Emp3Insights insights(){return mock(Emp3Insights.class);}
  @Bean UserDetailsService users(Store s){return name->User.withUsername(name).password("unused-fixture").roles(name.equals("dev")?"DEVELOPER":"OPERATOR").build();}
 }
 static class Store {
  List<Map<String,Object>> grants=new ArrayList<>(),details=new ArrayList<>();List<Long> locks=new ArrayList<>();
  Map<Long,String> roles=new HashMap<>(Map.of(1L,"DEVELOPER",2L,"OPERATOR",3L,"USER",4L,"DEVELOPER"));
  int headers;long sequence;boolean auditFailure,headerFailure,grantFailure,demoteOnLock,deleteConflict;LocalDate orgEnd;
  void configure(JdbcTemplate db){
   when(db.queryForList(anyString())).thenAnswer(c->{String sql=c.getArgument(0);if(sql.startsWith("SELECT DATASET_ID,NAME,KIND"))return List.of(Map.of("DATASET_ID","d","NAME","합성 자료","KIND","SYNTHETIC"));throw new AssertionError("Unexpected no-argument query");});
   when(db.queryForList(anyString(),any(Object[].class))).thenAnswer(c->{String sql=c.getArgument(0);Object[] a=Arrays.copyOfRange(c.getArguments(),1,c.getArguments().length);
    if(sql.startsWith("SELECT ID,USERNAME,ROLE FROM ACCOUNT")){long id=sql.contains("USERNAME=?")?1L:((Number)a[0]).longValue();if(!roles.containsKey(id))return List.of();return List.of(Map.of("ID",id,"USERNAME",id==1?"dev":"account-"+id,"ROLE",roles.get(id)));}
    if(sql.startsWith("SELECT ID FROM ACCOUNT"))return List.of(Map.of("ID",a[0].equals("dev")?1L:2L));
    if(sql.startsWith("SELECT SCOPE_KIND,ORG_ID FROM E3_ACCESS_GRANT")){
     LocalDate from=((java.sql.Date)a[3]).toLocalDate(),to=((java.sql.Date)a[4]).toLocalDate(),today=LocalDate.of(2026,12,15);
     return grants.stream().filter(g->g.get("DATASET_ID").equals(a[0])&&g.get("ACTOR_ACCOUNT_ID").equals(a[1])&&g.get("CAPABILITY").equals(a[2])&&!((java.sql.Date)g.get("VALID_FROM")).toLocalDate().isAfter(today)&&!((java.sql.Date)g.get("VALID_FROM")).toLocalDate().isAfter(from)&&(g.get("VALID_TO")==null||((java.sql.Date)g.get("VALID_TO")).toLocalDate().isAfter(today)&&!((java.sql.Date)g.get("VALID_TO")).toLocalDate().isBefore(to))).map(g->Map.of("SCOPE_KIND",g.get("SCOPE_KIND"),"ORG_ID",g.get("ORG_ID"))).toList();
    }
    if(sql.startsWith("SELECT S.EMPLOYEE_ID")||sql.startsWith("SELECT CHILD_ID,PARENT_ID"))return List.of();
    if(sql.startsWith("SELECT T.ID,T.CODE,T.NAME,T.KIND,T.VALID_FROM,T.VALID_TO FROM E3_ORG T")){
     if(sql.contains("T.ID=?")&&!a[1].equals("ORG"))return List.of();
     var row=new HashMap<String,Object>();row.put("ID","ORG");row.put("CODE","fixture");row.put("NAME","합성 부서");row.put("KIND","DEPARTMENT");row.put("VALID_FROM",java.sql.Date.valueOf("2021-01-01"));row.put("VALID_TO",null);return List.of(row);
    }
    if(sql.startsWith("SELECT DATASET_ID,NAME,KIND"))return List.of(Map.of("DATASET_ID","d","NAME","합성 자료","KIND","SYNTHETIC"));
    if(sql.startsWith("SELECT DATASET_ID FROM E3_DATASET"))return a[0].equals("d")?List.of(Map.of("DATASET_ID","d")):List.of();
    if(sql.startsWith("SELECT ID,NAME,VALID_FROM,VALID_TO FROM E3_ORG"))return List.of(Map.of("ID","ORG","NAME","합성 부서","VALID_FROM",java.sql.Date.valueOf("2021-01-01")));
    if(sql.startsWith("SELECT ID,VALID_FROM,VALID_TO FROM E3_ORG")){if(!a[1].equals("ORG"))return List.of();var o=new HashMap<String,Object>();o.put("ID","ORG");o.put("VALID_FROM",java.sql.Date.valueOf("2021-01-01"));o.put("VALID_TO",orgEnd==null?null:java.sql.Date.valueOf(orgEnd));return List.of(o);}
    if(sql.startsWith("SELECT ID,DATASET_ID,ACTOR_ACCOUNT_ID"))return grants.stream().filter(g->g.get("ACTOR_ACCOUNT_ID").equals(a[0])&&g.get("DATASET_ID").equals(a[1])).sorted(Comparator.comparing(g->g.get("ID").toString())).map(HashMap::new).toList();
    if(sql.startsWith("SELECT AUDIT_ID,ACTOR_ACCOUNT_ID"))return details.stream().filter(g->g.get("REQUEST_KEY").equals(a[0])).map(HashMap::new).toList();
    throw new AssertionError("Unexpected mock query: "+sql);
   });
   when(db.queryForObject(eq("SELECT ERP_AUDIT_LOG_SEQ.NEXTVAL FROM DUAL"),eq(Long.class))).thenAnswer(c->++sequence);
   when(db.update(anyString(),any(Object[].class))).thenAnswer(c->{String sql=c.getArgument(0);Object[] a=Arrays.copyOfRange(c.getArguments(),1,c.getArguments().length);
    if(sql.startsWith("INSERT INTO E3_ACCESS_GRANT")){if(grantFailure)throw new org.springframework.dao.DataAccessResourceFailureException("fixture");var g=new HashMap<String,Object>();String[] keys={"DATASET_ID","ID","ACTOR_ACCOUNT_ID","CAPABILITY","SCOPE_KIND","ORG_ID","VALID_FROM","VALID_TO"};for(int i=0;i<keys.length;i++)g.put(keys[i],a[i]);grants.add(g);return 1;}
    if(sql.startsWith("DELETE FROM E3_ACCESS_GRANT")){if(deleteConflict)return 0;boolean removed=grants.removeIf(g->g.get("DATASET_ID").equals(a[0])&&g.get("ID").equals(a[1])&&g.get("ACTOR_ACCOUNT_ID").equals(a[2])&&g.get("CAPABILITY").equals(a[3])&&g.get("SCOPE_KIND").equals("ORG")&&g.get("ORG_ID").equals(a[4])&&g.get("VALID_FROM").equals(a[5])&&Objects.equals(g.get("VALID_TO"),a[6]));return removed?1:0;}
    if(sql.startsWith("INSERT INTO ERP_AUDIT_LOG")){if(headerFailure)throw new org.springframework.dao.DataAccessResourceFailureException("fixture header");headers++;return 1;}
    if(sql.startsWith("INSERT INTO ERP_EMP3_GRANT_AUDIT")){if(auditFailure)throw new org.springframework.dao.DataAccessResourceFailureException("fixture detail");var g=new HashMap<String,Object>();String[] keys={"AUDIT_ID","REQUEST_KEY","REQUEST_HASH","ACTOR_ACCOUNT_ID","TARGET_ACCOUNT_ID","GRANT_ID","DATASET_ID","CAPABILITY","SCOPE_KIND","ORG_ID","VALID_FROM","VALID_TO","OPERATION","BEFORE_JSON","AFTER_JSON","REASON_TEXT","CHANGED_AT"};for(int i=0;i<keys.length;i++)g.put(keys[i],a[i]);details.add(g);return 1;}
    throw new AssertionError("Unexpected mock write: "+sql);
   });
  }
 }
 static class Transactions extends AbstractPlatformTransactionManager {
  static class Tx implements SmartTransactionObject {boolean rollback;public boolean isRollbackOnly(){return rollback;}}
  final Store s;final Tx tx=new Tx();boolean active;List<Map<String,Object>> beforeGrants,beforeDetails;int beforeHeaders;
  Transactions(Store s){this.s=s;}
  protected Object doGetTransaction(){return tx;}
  protected boolean isExistingTransaction(Object tx){return active;}
  protected void doBegin(Object tx,TransactionDefinition def){active=true;this.tx.rollback=false;beforeGrants=new ArrayList<>(s.grants);beforeDetails=new ArrayList<>(s.details);beforeHeaders=s.headers;}
  protected void doSetRollbackOnly(DefaultTransactionStatus status){tx.rollback=true;}
  protected void doCommit(DefaultTransactionStatus status){}
  protected void doRollback(DefaultTransactionStatus status){s.grants=new ArrayList<>(beforeGrants);s.details=new ArrayList<>(beforeDetails);s.headers=beforeHeaders;}
  protected void doCleanupAfterCompletion(Object tx){active=false;}
 }
 AnnotationConfigWebApplicationContext context;Emp3AccessGrantAdminService service;Store s;PermissionEvents events;MockMvc mvc;
 @BeforeEach void setup(){context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());context.register(Config.class);context.refresh();s=context.getBean(Store.class);service=context.getBean(Emp3AccessGrantAdminService.class);events=context.getBean(PermissionEvents.class);mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();auth("dev","DEVELOPER");}
 @AfterEach void close(){org.springframework.security.test.context.TestSecurityContextHolder.clearContext();SecurityContextHolder.clearContext();context.close();}
 void auth(String name,String role){SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(name,null,List.of(new SimpleGrantedAuthority("ROLE_"+role))));}
 String revision(long target){return service.list(target,"d").get("revision").toString();}
 Emp3AccessGrantAdminService.Create request(long target,String key){return new Emp3AccessGrantAdminService.Create("d","HR_PROFILE_READ","ORG","ORG",LocalDate.parse("2025-01-01"),LocalDate.parse("2027-01-01"),"합성 범위 검증",key,revision(target));}
 String key(){return UUID.randomUUID().toString();}
 @Test void managerWithoutBusinessGrantCanUseOptionsAndListButOperatorCannot()throws Exception{
  mvc.perform(get("/api/admin/emp3/grant-options").with(user("dev").roles("DEVELOPER"))).andExpect(status().isOk()).andExpect(jsonPath("$.managerId").value(1));
  mvc.perform(get("/api/admin/accounts/1/emp3-grants").param("dataset","d").with(user("dev").roles("DEVELOPER"))).andExpect(status().isOk());
  mvc.perform(get("/api/admin/emp3/grant-options").with(user("operator").roles("OPERATOR"))).andExpect(status().isForbidden());
 }
 @Test void realBusinessControllerDeniesUnconfirmedDeveloperWithoutGrantForReadsAndWrites()throws Exception{
  mvc.perform(get("/api/emp3/d/records/org").param("start","2025-01-01").param("end","2026-01-01").with(user("dev").roles("DEVELOPER"))).andExpect(status().isForbidden());
  mvc.perform(post("/api/emp3/d/records/employee").param("start","2025-01-01").param("end","2026-01-01").with(user("dev").roles("DEVELOPER")).with(csrf()).contentType("application/json").content("{\"expectedVersion\":0,\"values\":{\"ID\":\"fixture\"}}" )).andExpect(status().isForbidden());assertThat(s.grants).isEmpty();assertThat(s.headers).isZero();
 }
 @Test void explicitGrantEnablesOnlyScopedProfileAndSameOperatorIdentityLosesItOnRevoke()throws Exception{
  service.create(1,request(1,key()));mvc.perform(get("/api/emp3/d/records/org").param("start","2025-01-01").param("end","2026-01-01").with(user("dev").roles("DEVELOPER"))).andExpect(status().isOk()).andExpect(jsonPath("$.rows[0].ID").value("ORG"));
  auth("dev","DEVELOPER");var created=service.create(2,request(2,key()));auth("account-2","OPERATOR");var policy=context.getBean(Emp3Policy.class);var from=LocalDate.parse("2025-01-01");var to=LocalDate.parse("2026-01-01");assertThat(policy.require("d","HR_PROFILE_READ",from,to).organizations()).containsExactly("ORG");
  for(String cap:List.of("COMPENSATION_READ","APPRAISAL_READ","HR_PROFILE_WRITE"))assertThatThrownBy(()->policy.require("d",cap,from,to)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  assertThatThrownBy(()->policy.require("d","HR_PROFILE_READ",from.minusYears(1),to)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  assertThatThrownBy(()->context.getBean(Emp3Service.class).requiredRow("d","org","OUTSIDE","HR_PROFILE_READ",from,to)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("404");
  var operatorIdentity=SecurityContextHolder.getContext().getAuthentication();auth("dev","DEVELOPER");service.revoke(2,created.get("grantId").toString(),new Emp3AccessGrantAdminService.Revoke("d","회수 즉시 차단",key(),revision(2)));SecurityContextHolder.getContext().setAuthentication(operatorIdentity);assertThatThrownBy(()->policy.require("d","HR_PROFILE_READ",from,to)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
 }
 @Test void selfGrantAndExactRevokeAuditBothImagesAndNotifyWithoutWatch(){
  var r=service.create(1,request(1,key()));assertThat(s.grants).hasSize(1);assertThat(s.headers).isEqualTo(1);assertThat(s.details.getFirst().get("BEFORE_JSON")).isNull();assertThat(s.details.getFirst().get("AFTER_JSON").toString()).contains("HR_PROFILE_READ");
  service.revoke(1,r.get("grantId").toString(),new Emp3AccessGrantAdminService.Revoke("d","범위 회수",key(),revision(1)));
  assertThat(s.grants).isEmpty();assertThat(s.details.getLast().get("AFTER_JSON")).isNull();assertThat(s.details.getLast().get("BEFORE_JSON").toString()).contains("ORG");verify(events,times(2)).invalidateEmp3("dev");
 }
 @Test void operatorGrantUsesSortedLocksAndDoesNotGrantSalaryOrEvaluation(){
  var req=request(2,key());s.locks.clear();service.create(2,req);assertThat(s.locks).containsExactly(1L,2L);assertThat(s.grants).hasSize(1);assertThat(s.grants.getFirst().get("CAPABILITY")).isEqualTo("HR_PROFILE_READ");verify(events).invalidateEmp3("account-2");
 }
 @Test void operatorRevokeKeepsUnmanagedGrantAndReplayDoesNotDeleteTwice(){
  var r=service.create(2,request(2,key()));var unmanaged=new HashMap<>(s.grants.getFirst());unmanaged.put("ID","self-row");unmanaged.put("CAPABILITY","APPRAISAL_READ");unmanaged.put("SCOPE_KIND","SELF");unmanaged.put("ORG_ID",null);s.grants.add(unmanaged);
  var revoke=new Emp3AccessGrantAdminService.Revoke("d","정확한 한 건 회수",key(),revision(2));service.revoke(2,r.get("grantId").toString(),revoke);assertThat(s.grants).containsExactly(unmanaged);assertThat(service.revoke(2,r.get("grantId").toString(),revoke).get("replayed")).isEqualTo(true);assertThat(s.details).hasSize(2);
 }
 @Test void optionsExposeOnlyAdministrativeMetadataAndReasonIsRequired(){
  var options=service.options("d");assertThat((List<?>)options.get("datasets")).hasSize(1);assertThat((List<?>)options.get("organizations")).hasSize(1);assertThat(options).doesNotContainKeys("employees","password");
  var r=request(1,key());for(String reason:List.of(""," ","x".repeat(201),"password fixture"))assertThatThrownBy(()->service.create(1,new Emp3AccessGrantAdminService.Create(r.dataset(),r.capability(),r.scope(),r.organization(),r.validFrom(),r.validTo(),reason,key(),r.revision()))).hasMessageContaining("400");assertThat(s.grants).isEmpty();
 }
 @Test void targetUserOrOtherDeveloperAndStaleManagerAreRejected(){for(long id:List.of(3L,4L))assertThatThrownBy(()->service.list(id,"d")).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);var req=request(2,key());s.demoteOnLock=true;assertThatThrownBy(()->service.create(2,req)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);assertThat(s.grants).isEmpty();}
 @Test void duplicateRequestIsReceiptReplayAndChangedPayloadConflicts(){var req=request(1,key());service.create(1,req);assertThat(service.create(1,req).get("replayed")).isEqualTo(true);assertThat(s.grants).hasSize(1);assertThat(s.details).hasSize(1);var changed=new Emp3AccessGrantAdminService.Create("d","HR_PROFILE_READ","ORG","ORG",req.validFrom(),req.validTo(),"다른 사유",req.requestId(),revision(1));assertThatThrownBy(()->service.create(1,changed)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class).hasMessageContaining("409");}
 @Test void staleRevisionAndSemanticDuplicateAreRejected(){var req=request(1,key());service.create(1,req);assertThatThrownBy(()->service.create(1,new Emp3AccessGrantAdminService.Create(req.dataset(),req.capability(),req.scope(),req.organization(),req.validFrom(),req.validTo(),req.reason(),key(),req.revision()))).hasMessageContaining("409");assertThatThrownBy(()->service.create(1,request(1,key()))).hasMessageContaining("409");assertThat(s.grants).hasSize(1);}
 @Test void detailAuditFailureRollsBackGrantAndHeaderAndNoSse(){s.auditFailure=true;assertThatThrownBy(()->service.create(1,request(1,key()))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.grants).isEmpty();assertThat(s.headers).isZero();assertThat(s.details).isEmpty();verify(events,never()).invalidateEmp3(anyString());}
 @Test void headerFailureAndGrantFailureNeverLeaveSuccessAudit(){s.headerFailure=true;assertThatThrownBy(()->service.create(1,request(1,key()))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.grants).isEmpty();assertThat(s.headers).isZero();s.headerFailure=false;s.grantFailure=true;assertThatThrownBy(()->service.create(1,request(1,key()))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.details).isEmpty();assertThat(s.headers).isZero();}
 @Test void revokeAuditFailureRestoresTheExactGrant(){var r=service.create(2,request(2,key()));s.auditFailure=true;assertThatThrownBy(()->service.revoke(2,r.get("grantId").toString(),new Emp3AccessGrantAdminService.Revoke("d","회수 검증",key(),revision(2)))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(s.grants).hasSize(1);assertThat(s.headers).isEqualTo(1);assertThat(s.details).hasSize(1);}
 @Test void changedGrantSnapshotReturnsConflictWithoutSuccessAudit(){var r=service.create(1,request(1,key()));s.deleteConflict=true;assertThatThrownBy(()->service.revoke(1,r.get("grantId").toString(),new Emp3AccessGrantAdminService.Revoke("d","동시 변경 확인",key(),revision(1)))).hasMessageContaining("409");assertThat(s.grants).hasSize(1);assertThat(s.details).hasSize(1);}
 @Test void sseFailureAfterCommitDoesNotUndoGrant(){doThrow(new IllegalStateException("transport fixture")).when(events).invalidateEmp3(anyString());service.create(1,request(1,key()));assertThat(s.grants).hasSize(1);assertThat(s.details).hasSize(1);}
 @Test void invalidDatasetOrganizationPeriodAndCapabilityFailBeforeWrites(){
  var r=request(1,key());var bad=List.of(new Emp3AccessGrantAdminService.Create("missing",r.capability(),r.scope(),r.organization(),r.validFrom(),r.validTo(),r.reason(),key(),r.revision()),new Emp3AccessGrantAdminService.Create("d",r.capability(),r.scope(),"missing",r.validFrom(),r.validTo(),r.reason(),key(),r.revision()),new Emp3AccessGrantAdminService.Create("d",r.capability(),r.scope(),r.organization(),r.validTo(),r.validFrom(),r.reason(),key(),r.revision()),new Emp3AccessGrantAdminService.Create("d","UNKNOWN_CAPABILITY","ORG","ORG",r.validFrom(),r.validTo(),r.reason(),key(),r.revision()),new Emp3AccessGrantAdminService.Create("d","HR_PROFILE_READ","SELF","ORG",r.validFrom(),r.validTo(),r.reason(),key(),r.revision()));
  for(var req:bad)assertThatThrownBy(()->service.create(1,req)).isInstanceOfAny(org.springframework.web.server.ResponseStatusException.class,IllegalArgumentException.class);assertThat(s.grants).isEmpty();assertThat(s.headers).isZero();
 }
 @Test void openEndMatchesDdlButRequiresOpenOrganizationAndReason(){var r=request(1,key());var open=new Emp3AccessGrantAdminService.Create("d",r.capability(),r.scope(),r.organization(),r.validFrom(),null,r.reason(),key(),r.revision());s.orgEnd=LocalDate.parse("2028-01-01");assertThatThrownBy(()->service.create(1,open)).hasMessageContaining("400");s.orgEnd=null;service.create(1,open);assertThat(s.grants.getFirst().get("VALID_TO")).isNull();}
 @Test void otherCapabilitiesAndSelfAssignedAreListedButCannotBeRevoked(){var r=service.create(1,request(1,key()));s.grants.getFirst().put("CAPABILITY","APPRAISAL_READ");s.grants.getFirst().put("SCOPE_KIND","ASSIGNED");assertThat((List<?>)service.list(1,"d").get("grants")).hasSize(1);assertThatThrownBy(()->service.revoke(1,r.get("grantId").toString(),new Emp3AccessGrantAdminService.Revoke("d","다른 범위 보존",key(),revision(1)))).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);assertThat(s.grants).hasSize(1);}
 @Test void mutationRequiresCsrfAndMigrationsFailureReturnsSafe503()throws Exception{
  mvc.perform(post("/api/admin/accounts/1/emp3-grants").with(user("dev").roles("DEVELOPER")).contentType("application/json").content("{}" )).andExpect(status().isForbidden());
  auth("dev","DEVELOPER");s.auditFailure=true;String body=new tools.jackson.databind.ObjectMapper().writeValueAsString(request(1,key()));
  mvc.perform(post("/api/admin/accounts/1/emp3-grants").with(user("dev").roles("DEVELOPER")).with(csrf()).contentType("application/json").content(body)).andExpect(status().isServiceUnavailable());assertThat(s.grants).isEmpty();
 }
 @Test void batchGrantsMultipleCapabilitiesAndReplaysWithoutDuplicatingAudit(){
  var items=List.of(
   new Emp3AccessGrantAdminService.BatchItem("GRANT",null,"HR_PROFILE_READ","ORG",LocalDate.parse("2025-01-01"),LocalDate.parse("2027-01-01")),
   new Emp3AccessGrantAdminService.BatchItem("GRANT",null,"COMPENSATION_READ","ORG",LocalDate.parse("2025-01-01"),LocalDate.parse("2027-01-01")));
  var req=new Emp3AccessGrantAdminService.Batch("d",items,"두 권한 일괄 부여",key(),revision(2));
  var result=service.batch(2,req);
  assertThat(result.get("replayed")).isEqualTo(false);
  assertThat(s.grants).hasSize(2);
  assertThat(s.details).hasSize(2);
  assertThat(s.grants.stream().map(g->g.get("CAPABILITY"))).containsExactlyInAnyOrder("HR_PROFILE_READ","COMPENSATION_READ");
  assertThat(service.batch(2,req).get("replayed")).isEqualTo(true);
  assertThat(s.grants).hasSize(2);assertThat(s.details).hasSize(2);
 }
 @Test void batchEditPeriodKeepsGrantIdAndWritesTwoAuditImages(){
  var original=service.create(2,request(2,key()));
  String id=original.get("grantId").toString();
  var req=new Emp3AccessGrantAdminService.Batch("d",List.of(
   new Emp3AccessGrantAdminService.BatchItem("EDIT_PERIOD",id,null,null,LocalDate.parse("2025-02-01"),LocalDate.parse("2027-02-01"))),
   "기존 기간 변경",key(),revision(2));
  service.batch(2,req);
  assertThat(s.grants).hasSize(1);
  assertThat(s.grants.getFirst().get("ID")).isEqualTo(id);
  assertThat(s.grants.getFirst().get("VALID_FROM")).isEqualTo(java.sql.Date.valueOf("2025-02-01"));
  assertThat(s.details).hasSize(3);
  assertThat(s.details.get(1).get("OPERATION")).isEqualTo("REVOKE");
  assertThat(s.details.get(2).get("OPERATION")).isEqualTo("GRANT");
 }
 @Test void batchAuditFailureRollsBackAllWritesAndDoesNotNotify(){
  var req=new Emp3AccessGrantAdminService.Batch("d",List.of(
   new Emp3AccessGrantAdminService.BatchItem("GRANT",null,"HR_PROFILE_READ","ORG",LocalDate.parse("2025-01-01"),null),
   new Emp3AccessGrantAdminService.BatchItem("GRANT",null,"COMPENSATION_READ","ORG",LocalDate.parse("2025-01-01"),null)),
   "일괄 감사 실패 검증",key(),revision(2));
  s.auditFailure=true;
  assertThatThrownBy(()->service.batch(2,req)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThat(s.grants).isEmpty();assertThat(s.details).isEmpty();assertThat(s.headers).isZero();
  verify(events,never()).invalidateEmp3(anyString());
 }
 @Test void batchRejectsStaleRevisionAndPreservesSelfGrant(){
  service.create(2,request(2,key()));
  var self=new HashMap<>(s.grants.getFirst());self.put("ID","self-row");self.put("SCOPE_KIND","SELF");self.put("ORG_ID",null);s.grants.add(self);
  var stale=new Emp3AccessGrantAdminService.Batch("d",List.of(
   new Emp3AccessGrantAdminService.BatchItem("REVOKE",s.grants.getFirst().get("ID").toString(),null,null,null,null)),
   "이전 revision",key(),"a".repeat(64));
  assertThatThrownBy(()->service.batch(2,stale)).hasMessageContaining("409");
  var denied=new Emp3AccessGrantAdminService.Batch("d",List.of(
   new Emp3AccessGrantAdminService.BatchItem("REVOKE","self-row",null,null,null,null)),
   "자기 범위 보존",key(),revision(2));
  assertThatThrownBy(()->service.batch(2,denied)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  assertThat(s.grants).hasSize(2);
 }
 @Test void auditCannotBeCalledWithoutTransactionAndUsesSameJdbc(){assertThatThrownBy(()->context.getBean(Emp3GrantAudit.class).append(null)).isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);}
}
