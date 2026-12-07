package jin.boot.erp.emp3;
import jin.boot.erp.ErpModuleV1Application;
import java.nio.file.*;import java.time.*;import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.access.AccessDeniedException;


/** Test classpath only. Oracle rehearsal source, memory identities/scopes, every API write is blocked. */
public class Emp3UiServer {
 public static final String PASSWORD="Synthetic-screen-only!";
 public static volatile boolean revoked,brokenAudit;
 static final java.util.concurrent.ConcurrentHashMap<String,jakarta.servlet.http.HttpSession> sessions=new java.util.concurrent.ConcurrentHashMap<>();
 static void expireSessions(){sessions.values().forEach(session->{try{session.invalidate();}catch(IllegalStateException alreadyExpired){}});sessions.clear();}
 public static final java.util.concurrent.atomic.AtomicLong reads=new java.util.concurrent.atomic.AtomicLong();
 @TestConfiguration public static class Fixture {
  @Bean @Primary Emp3Audit fixtureAudit(){return new Emp3Audit(null,false){@Override public void read(long actor,long count){if(brokenAudit)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"Fixture audit down");reads.incrementAndGet();}};}
  @Bean @Primary Emp3RevisionSource fixtureRevision(){return new Emp3RevisionSource(null){@Override public String snapshot(String username,String dataset){return revoked?null:username+":"+brokenAudit;}};}
  @Bean @Primary UserDetailsService fixtureUsers(){String hash=new BCryptPasswordEncoder().encode(PASSWORD);return username->{if(!Set.of("emp3-admin","emp3-hr","emp3-payroll","emp3-finance","emp3-none").contains(username))throw new UsernameNotFoundException("Fixture missing");return User.withUsername(username).password(hash).roles("USER").build();};}
  @Bean @Primary Emp3Policy fixtureScopes(JdbcTemplate db){return new Emp3Policy(db){@Override public Scope require(String dataset,String capability,LocalDate start,LocalDate end){
   var auth=SecurityContextHolder.getContext().getAuthentication();String user=auth==null?"":auth.getName();
   boolean hr=user.equals("emp3-admin")||user.equals("emp3-hr")&&capability.endsWith("_READ"),payroll=user.equals("emp3-payroll"),finance=user.equals("emp3-finance");
   if(revoked||!dataset.equals("SYN-full-009a46312bca")||!hr&&!(payroll&&Set.of("HR_PROFILE_READ","COMPENSATION_READ","LABOR_COST_READ").contains(capability))&&!(finance&&capability.equals("HR_PROFILE_READ")))throw new AccessDeniedException("Fixture denies");
   Set<String> org=finance?Set.of("FIN"):new HashSet<>(db.queryForList("SELECT ID FROM E3_ORG WHERE DATASET_ID=?",String.class,dataset));return new Scope(-1,"E00100",org,false,false);
  }};}
  @Bean @Primary Emp3Workspace fixtureWorkspace(Emp3Service service){return new Emp3Workspace(service){@Override public Map<String,Object> context(String dataset,LocalDate start,LocalDate end){var result=new LinkedHashMap<>(super.context(dataset,start,end));result.put("testOnly",true);result.put("testOnlyReadOnly",true);result.put("version",0);var resources=new LinkedHashMap<String,Object>();((Map<?,?>)result.get("resources")).forEach((key,value)->{var meta=new LinkedHashMap<>((Map<String,Object>)value);meta.put("write",false);resources.put(key.toString(),meta);});result.put("resources",resources);result.put("capabilities",((java.util.Collection<String>)result.get("capabilities")).stream().filter(c->c.endsWith("_READ")).toList());return result;}};}
  @Bean org.springframework.boot.web.servlet.FilterRegistrationBean<jakarta.servlet.Filter> readOnlyRequests(){var bean=new org.springframework.boot.web.servlet.FilterRegistrationBean<jakarta.servlet.Filter>();bean.setFilter((request,response,chain)->{var req=(jakarta.servlet.http.HttpServletRequest)request;if(Set.of("GET","HEAD","OPTIONS").contains(req.getMethod())&&req.getRequestURI().startsWith("/api/")&&!req.getRequestURI().startsWith("/api/emp3/")&&!Set.of("/api/auth/me","/api/auth/events","/api/csrf").contains(req.getRequestURI())){((jakarta.servlet.http.HttpServletResponse)response).sendError(404);return;}if(req.getRequestURI().equals("/register")||!Set.of("GET","HEAD","OPTIONS").contains(req.getMethod())&&!(req.getMethod().equals("POST")&&(Set.of("/login","/logout").contains(req.getRequestURI())||req.getRequestURI().matches("/api/emp3/[A-Za-z0-9_.:-]{1,64}/sensitivity")))){((jakarta.servlet.http.HttpServletResponse)response).sendError(405);return;}chain.doFilter(request,response);var session=req.getSession(false);if(session!=null){Object saved=session.getAttribute("SPRING_SECURITY_CONTEXT");if(saved instanceof org.springframework.security.core.context.SecurityContext security&&security.getAuthentication()!=null&&Set.of("emp3-admin","emp3-hr","emp3-payroll","emp3-finance","emp3-none").contains(security.getAuthentication().getName()))sessions.put(session.getId(),session);}});bean.setOrder(0);return bean;}

 }
 /** LAN must be an explicit RFC1918 address actually assigned to this host. Wildcard/public binds fail closed. */
 static String previewAddress(String mode,String address)throws Exception {
  if(mode.equals("Local")){if(!address.equals("127.0.0.1"))throw new IllegalArgumentException("Local loopback required");return address;}
  if(!mode.equals("Lan")||!address.matches("[0-9.]{7,15}"))throw new IllegalArgumentException("Explicit LAN IPv4 required");
  var ip=java.net.InetAddress.getByName(address);byte[] b=ip.getAddress();int first=Byte.toUnsignedInt(b[0]),second=Byte.toUnsignedInt(b[1]);
  if(b.length!=4||!(first==10||first==172&&second>=16&&second<=31||first==192&&second==168))throw new IllegalArgumentException("Private IPv4 required");
  var network=java.net.NetworkInterface.getByInetAddress(ip);if(network==null||!network.isUp()||network.isLoopback())throw new IllegalArgumentException("Assigned LAN interface required");return address;
 }
 public static void main(String[] args)throws Exception {
  if(!System.getenv("DB_USERNAME").startsWith("E3_REHEARSAL_"))throw new IllegalStateException("Rehearsal schema required");
  int port=Integer.parseInt(System.getenv().getOrDefault("ERP_EMP3_PREVIEW_PORT","18089"));if(port<18089||port>18199)throw new IllegalArgumentException("Preview port range");String runtime=port==18089?".runtime/emp3-ui":".runtime/emp3-ui-"+port;Files.createDirectories(Path.of(runtime));System.setProperty("erp.runtime.directory",runtime);String runId=System.getenv().getOrDefault("ERP_EMP3_PREVIEW_RUN_ID",UUID.randomUUID().toString());UUID.fromString(runId);System.setProperty("erp.runtime.id",runId);
  System.setProperty("server.port",Integer.toString(port));System.setProperty("server.address",previewAddress(System.getenv().getOrDefault("ERP_EMP3_PREVIEW_MODE","Local"),System.getenv().getOrDefault("ERP_EMP3_PREVIEW_ADDRESS","127.0.0.1")));
  System.setProperty("spring.jpa.hibernate.ddl-auto","none");System.setProperty("spring.sql.init.mode","never");System.setProperty("erp.bootstrap.enabled","false");System.setProperty("erp.audit.enabled","false");System.setProperty("erp.analytics.enabled","false");System.setProperty("erp.browser.enabled","false");
  var app=new SpringApplication(ErpModuleV1Application.class,Fixture.class);app.setDefaultProperties(Map.of("erp.audit.enabled","false","erp.bootstrap.enabled","false","erp.browser.enabled","false","erp.runtime.directory",runtime,"erp.runtime.id",UUID.randomUUID().toString()));var context=app.run(args);
  Thread.ofPlatform().daemon().start(()->{String last="";while(context.isActive())try{Path command=Path.of(runtime,"command");if(Files.exists(command)){String text=Files.readString(command).strip();if(!text.equals(last)){last=text;if(text.equals("expire"))expireSessions();if(text.equals("revoke")||text.equals("silent-revoke"))revoked=true;else if(text.equals("grant"))revoked=false;brokenAudit=text.equals("audit-down");var events=context.getBean(jin.boot.erp.security.PermissionEvents.class);for(String username:List.of("emp3-admin","emp3-hr","emp3-payroll","emp3-finance")){if(text.equals("disconnect"))events.closeUser(username);else if(!text.equals("silent-revoke")){events.changed(new jin.boot.erp.security.PermissionEvents.Changed(username));if(!text.equals("same"))events.invalidateEmp3(username);}}}}Files.writeString(Path.of(runtime,"audit-proof.json"),"{\"mockDurableReads\":"+reads.get()+",\"realAuditWrites\":0,\"revoked\":"+revoked+"}");Thread.sleep(200);}catch(Exception e){return;}});
 }
}
