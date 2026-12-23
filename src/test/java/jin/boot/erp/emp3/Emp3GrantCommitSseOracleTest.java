package jin.boot.erp.emp3;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import javax.sql.DataSource;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.datasource.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import jin.boot.erp.security.PermissionEvents;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;

/** Preparation only until BOTH explicit commit/cleanup approval gates are set. Never scans production components. */
@EnabledIfEnvironmentVariable(named="ERP_GRANT_COMMIT_IT",matches="true")
class Emp3GrantCommitSseOracleTest {
    static DataSource source;
    static Plan plan;
    static String probeKey;
    record Plan(String run,String dataset,String org,long developer,long operator,String developerName,String operatorName,
                LocalDate from,LocalDate to,String grantRequest,String revokeRequest,List<String> baseline) {}
    static final Path ROOT=Path.of("C:/ERPModuleV2-GrantTest");
    static final Path MANIFEST_ROOT=ROOT.resolve(".runtime/grant-commit");
    static final String REASON="GC6 isolated commit validation";
    static void validate(Plan p) {
        if(p==null||!p.run.matches("[0-9a-f]{32}")||!p.dataset.equals("GC6_"+p.run.substring(0,24))||!p.org.equals("GC6_ORG")
                ||p.developer<900_000_000_000L||p.developer>=1_000_000_000_000L||p.operator!=p.developer+1
                ||!p.developerName.equals("gc6_"+p.run+"_dev")||!p.operatorName.equals("gc6_"+p.run+"_op")
                ||!p.to.isAfter(p.from)||p.baseline.size()!=4)throw new IllegalArgumentException("Invalid owned fixture manifest");
        UUID.fromString(p.grantRequest);UUID.fromString(p.revokeRequest);
        if(p.grantRequest.equals(p.revokeRequest))throw new IllegalArgumentException("Distinct audit keys required");
        for(String hash:p.baseline)if(!hash.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid baseline digest");
    }
    static String key(String request){return UUID.nameUUIDFromBytes((request+":0").getBytes(StandardCharsets.UTF_8)).toString();}
    static void persist(Plan p)throws IOException {
        validate(p);Files.createDirectories(MANIFEST_ROOT);Path file=MANIFEST_ROOT.resolve(p.run+".json"),temporary=MANIFEST_ROOT.resolve(p.run+".tmp");
        Files.writeString(temporary,new ObjectMapper().writeValueAsString(p),StandardCharsets.UTF_8);
        Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    static List<String> snapshot(JdbcTemplate db,Plan p) {
        return List.of(digest(db,"SELECT * FROM ACCOUNT WHERE ID NOT IN (?,?) ORDER BY ID",p.developer,p.operator),
            digest(db,"SELECT * FROM E3_ACCESS_GRANT WHERE DATASET_ID<>? ORDER BY DATASET_ID,ID",p.dataset),
            digest(db,"SELECT * FROM ERP_EMP3_GRANT_AUDIT WHERE DATASET_ID<>? ORDER BY AUDIT_ID",p.dataset),
            digest(db,"SELECT H.* FROM ERP_AUDIT_LOG H JOIN ERP_EMP3_GRANT_AUDIT D ON H.ID=D.AUDIT_ID WHERE D.DATASET_ID<>? ORDER BY H.ID",p.dataset));
    }
    static String digest(JdbcTemplate db,String sql,Object... args) {
        return db.query(sql,(ResultSetExtractor<String>)r->{try{var sha=MessageDigest.getInstance("SHA-256");while(r.next())for(int i=1;i<=r.getMetaData().getColumnCount();i++){
            String value=r.getString(i);sha.update((value==null?"NULL":value.length()+":"+value).getBytes(StandardCharsets.UTF_8));sha.update((byte)0);
        }return HexFormat.of().formatHex(sha.digest());}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}},args);
    }
    static void unchanged(JdbcTemplate db,Plan p){assertThat(snapshot(db,p).equals(p.baseline)).as("Existing data digests unchanged; values suppressed").isTrue();}
    static void requireCount(int actual,int expected){if(actual!=expected)throw new IllegalStateException("Owned cleanup row mismatch; transaction must roll back");}

    @Test void commitDeliversRealSseAndSameSessionIsDeniedAfterRevokeOrRecoverOwnedFixtures()throws Exception {
        assertThat(System.getenv("ERP_GRANT_COMMIT_APPROVAL")).isEqualTo("COMMIT_OWNED_FIXTURES_AUDITS_CLEANUP_AND_SEQUENCE_GAPS");
        assertThat(Path.of(System.getProperty("user.dir")).toRealPath()).isEqualTo(ROOT.toRealPath());
        var raw=new DriverManagerDataSource();raw.setDriverClassName("oracle.jdbc.OracleDriver");
        raw.setUrl(required("DB_URL"));raw.setUsername(required("DB_USERNAME"));raw.setPassword(required("DB_PASSWORD"));
        var props=new Properties();props.setProperty("oracle.net.CONNECT_TIMEOUT","5000");props.setProperty("oracle.jdbc.ReadTimeout","15000");raw.setConnectionProperties(props);
        source=raw;var db=new JdbcTemplate(source);db.setQueryTimeout(10);
        assertThat(db.queryForObject("SELECT SYS_CONTEXT('USERENV','CURRENT_SCHEMA') FROM DUAL",String.class)).isEqualTo("SCOTT");
        assertThat(db.queryForObject("SELECT SYS_CONTEXT('USERENV','CON_NAME') FROM DUAL",String.class)).isEqualTo("FREEPDB1");
        try(var c=source.getConnection()){assertThat(c.getMetaData().getDatabaseProductVersion().toLowerCase(Locale.ROOT)).contains("26ai");}
        requireCount(db.queryForObject("SELECT COUNT(*) FROM USER_TRIGGERS WHERE STATUS='ENABLED' AND TABLE_NAME IN ('ACCOUNT','ACCOUNT_PERMISSION','E3_DATASET','E3_ORG','E3_ACCESS_GRANT','ERP_AUDIT_LOG','ERP_EMP3_GRANT_AUDIT')",Integer.class),0);
        String recovery=System.getenv("ERP_GRANT_COMMIT_RECOVERY_MANIFEST");
        if(recovery!=null&&!recovery.isBlank()) {
            Path file=Path.of(recovery).toRealPath();if(!file.getParent().equals(MANIFEST_ROOT.toRealPath()))throw new IllegalArgumentException("Recovery path outside owned manifest directory");
            plan=new ObjectMapper().readValue(Files.readString(file),Plan.class);validate(plan);
            if(!file.getFileName().toString().equals(plan.run+".json"))throw new IllegalArgumentException("Recovery filename mismatch");
            cleanup(db,plan);return;
        }
        requireCount(db.queryForObject("SELECT COUNT(*) FROM E3_ACCESS_GRANT",Integer.class),3);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT",Integer.class),17);
        String run=UUID.randomUUID().toString().replace("-","");long id=900_000_000_000L+ThreadLocalRandom.current().nextLong(99_999_999_998L);
        var draft=new Plan(run,"GC6_"+run.substring(0,24),"GC6_ORG",id,id+1,"gc6_"+run+"_dev","gc6_"+run+"_op",
            LocalDate.now().minusDays(1),LocalDate.now().plusMonths(1),UUID.randomUUID().toString(),UUID.randomUUID().toString(),List.of());
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ACCOUNT WHERE ID IN (?,?) OR USERNAME IN (?,?)",Integer.class,id,id+1,draft.developerName,draft.operatorName),0);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM E3_DATASET WHERE DATASET_ID=?",Integer.class,draft.dataset),0);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM E3_ACCESS_GRANT WHERE ACTOR_ACCOUNT_ID IN (?,?)",Integer.class,id,id+1),0);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE ACTOR_ID IN (?,?) OR TARGET_ID IN (?,?)",Integer.class,id,id+1,id,id+1),0);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT WHERE REQUEST_KEY IN (?,?)",Integer.class,key(draft.grantRequest),key(draft.revokeRequest)),0);
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE EVENT_ID IN (?,?) OR REQUEST_ID IN (?,?)",Integer.class,key(draft.grantRequest),key(draft.revokeRequest),key(draft.grantRequest),key(draft.revokeRequest)),0);
        plan=new Plan(draft.run,draft.dataset,draft.org,id,id+1,draft.developerName,draft.operatorName,draft.from,draft.to,
            draft.grantRequest,draft.revokeRequest,snapshot(db,draft));persist(plan); // Durable recovery identity BEFORE the first COMMIT.
        System.out.println("GC6 recovery manifest: "+MANIFEST_ROOT.resolve(plan.run+".json"));
        ConfigurableApplicationContext app=null;InputStream sse=null;ExecutorService reader=null;
        try {
            seed(db,plan);
            probeKey=UUID.randomUUID().toString()+UUID.randomUUID();
            app=new SpringApplicationBuilder(ProbeApp.class).run("--server.address=127.0.0.1","--server.port=0",
                "--server.servlet.session.cookie.name=GC6_SESSION","--erp.browser.enabled=false","--erp.bootstrap.enabled=false",
                "--spring.jpa.hibernate.ddl-auto=none","--spring.sql.init.mode=never","--logging.level.org.hibernate=OFF",
                "--spring.lifecycle.timeout-per-shutdown-phase=10s");
            int port=app.getEnvironment().getRequiredProperty("local.server.port",Integer.class);
            var cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);var client=HttpClient.newBuilder().cookieHandler(cookies).connectTimeout(Duration.ofSeconds(5)).build();
            String base="http://127.0.0.1:"+port;var frames=new LinkedBlockingQueue<String>();
            var stream=client.send(request(base+"/gc6/events"),HttpResponse.BodyHandlers.ofInputStream());assertThat(stream.statusCode()).isEqualTo(200);sse=stream.body();
            InputStream input=sse;reader=Executors.newSingleThreadExecutor(r->{var thread=new Thread(r,"gc6-sse-reader");thread.setDaemon(true);return thread;});
            reader.submit(()->{try(var lines=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8))){String line;while((line=lines.readLine())!=null)if(line.startsWith("event:"))frames.offer(line.substring(6).strip());}catch(IOException expectedOnClose){/* closed by owner */}});
            assertThat(frames.poll(10,TimeUnit.SECONDS)).isEqualTo("ready");
            assertThat(status(client,base)).isEqualTo(403);
            String session=cookies.getCookieStore().getCookies().stream().filter(c->c.getName().equals("GC6_SESSION")).findFirst().orElseThrow().getValue();
            var service=app.getBean(Emp3AccessGrantAdminService.class);var tx=new TransactionTemplate(app.getBean(PlatformTransactionManager.class));tx.setTimeout(30);
            authenticate(plan.developerName,"DEVELOPER");
            tx.executeWithoutResult(s->{
                var item=new Emp3AccessGrantAdminService.BatchItem("GRANT",null,"HR_PROFILE_READ",plan.org,plan.from,plan.to);
                service.batch(plan.operator,new Emp3AccessGrantAdminService.Batch(plan.dataset,List.of(item),REASON,plan.grantRequest,service.list(plan.operator,plan.dataset).get("revision").toString()));
                assertThat(frames.poll()).as("No SSE delivery before database commit").isNull();
                // This independent JDBC connection cannot see the uncommitted grant or audit.
                requireCount(independentGrantCount(plan),0);
            });
            assertThat(frames.poll(10,TimeUnit.SECONDS)).isEqualTo("emp3-changed");assertThat(status(client,base)).isEqualTo(200);verifyAudits(db,plan,1);
            String grant=db.queryForObject("SELECT ID FROM E3_ACCESS_GRANT WHERE DATASET_ID=? AND ACTOR_ACCOUNT_ID=?",String.class,plan.dataset,plan.operator);
            tx.executeWithoutResult(s->{
                service.batch(plan.operator,new Emp3AccessGrantAdminService.Batch(plan.dataset,List.of(new Emp3AccessGrantAdminService.BatchItem("REVOKE",grant,null,null,null,null)),REASON,plan.revokeRequest,service.list(plan.operator,plan.dataset).get("revision").toString()));
                assertThat(frames.poll()).isNull();
            });
            assertThat(frames.poll(10,TimeUnit.SECONDS)).isEqualTo("emp3-changed");assertThat(status(client,base)).isEqualTo(403);verifyAudits(db,plan,2);
            assertThat(cookies.getCookieStore().getCookies().stream().anyMatch(c->c.getName().equals("GC6_SESSION")&&c.getValue().equals(session))).as("Same test session retained; cookie value suppressed").isTrue();
        } finally {
            SecurityContextHolder.clearContext();if(sse!=null)sse.close();if(reader!=null)reader.shutdownNow();if(app!=null)app.close();
            cleanup(db,plan); // Exact owned rows only; ownership mismatch causes rollback and retained manifest.
        }
    }
    static String required(String name){String value=System.getenv(name);if(value==null||value.isBlank())throw new IllegalStateException("Required environment missing: "+name);return value;}
    static int independentGrantCount(Plan p){try(var c=source.getConnection();var s=c.prepareStatement("SELECT COUNT(*) FROM E3_ACCESS_GRANT WHERE DATASET_ID=?")){
        s.setQueryTimeout(10);s.setString(1,p.dataset);try(var r=s.executeQuery()){r.next();return r.getInt(1);}
    }catch(java.sql.SQLException e){throw new IllegalStateException("Independent commit visibility probe failed",e);}}
    static HttpRequest request(String url){return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).header("X-GC6-Key",probeKey).GET().build();}
    static int status(HttpClient client,String base)throws Exception{return client.send(HttpRequest.newBuilder(URI.create(base+"/gc6/access")).timeout(Duration.ofSeconds(10)).header("X-GC6-Key",probeKey).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode();}
    static void authenticate(String name,String role){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(name,"unused",List.of(new SimpleGrantedAuthority("ROLE_"+role))));}
    static void seed(JdbcTemplate db,Plan p) {
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(s->{
            for(var a:List.of(new Object[]{p.developer,p.developerName,"DEVELOPER"},new Object[]{p.operator,p.operatorName,"OPERATOR"}))
                db.update("INSERT INTO ACCOUNT(ID,USERNAME,PASSWORD,ROLE,ENABLED,REGISTRATION_PENDING,READ_POLICY_MANAGED) VALUES(?,?,?,?,1,0,0)",a[0],a[1],"!GC6-NO-LOGIN-"+p.run,a[2]);
            db.update("INSERT INTO E3_DATASET(DATASET_ID,NAME,KIND,START_ON,END_ON,GEN_VERSION,LOCK_VERSION,LATEST_AS_OF) VALUES(?,?,'SYNTHETIC',?,?,'GC6',0,?)",p.dataset,"GC6 "+p.run,java.sql.Date.valueOf(p.from),java.sql.Date.valueOf(p.to),java.sql.Date.valueOf(p.from.plusDays(1)));
            db.update("INSERT INTO E3_ORG(DATASET_ID,ID,CODE,NAME,KIND,VALID_FROM,VALID_TO) VALUES(?,?,?,?,'DEPARTMENT',?,?)",p.dataset,p.org,p.org,"GC6 "+p.run,java.sql.Date.valueOf(p.from),java.sql.Date.valueOf(p.to));
        });
    }
    static void verifyAudits(JdbcTemplate db,Plan p,int expected){
        requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT D JOIN ERP_AUDIT_LOG H ON H.ID=D.AUDIT_ID AND H.REQUEST_ID=D.REQUEST_KEY AND H.EVENT_ID=D.REQUEST_KEY AND H.ACTOR_ID=D.ACTOR_ACCOUNT_ID AND H.TARGET_ID=D.TARGET_ACCOUNT_ID WHERE D.DATASET_ID=? AND D.ACTOR_ACCOUNT_ID=? AND D.TARGET_ACCOUNT_ID=? AND H.DOMAIN='EMP3' AND H.ACTION='PERMISSIONS' AND H.RESULT='SUCCESS'",Integer.class,p.dataset,p.developer,p.operator),expected);
    }
    static void cleanup(JdbcTemplate db,Plan p)throws IOException {
        validate(p);
        new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(s->{
            unchanged(db,p);
            var accounts=db.queryForList("SELECT ID,USERNAME,PASSWORD,ROLE,ENABLED,REGISTRATION_PENDING,READ_POLICY_MANAGED FROM ACCOUNT WHERE ID IN (?,?) FOR UPDATE",p.developer,p.operator);
            for(var a:accounts){long id=((Number)a.get("ID")).longValue();boolean dev=id==p.developer;
                if(!Objects.equals(a.get("USERNAME"),dev?p.developerName:p.operatorName)||!Objects.equals(a.get("PASSWORD"),"!GC6-NO-LOGIN-"+p.run)||!Objects.equals(a.get("ROLE"),dev?"DEVELOPER":"OPERATOR")
                    ||((Number)a.get("ENABLED")).intValue()!=1||((Number)a.get("REGISTRATION_PENDING")).intValue()!=0||((Number)a.get("READ_POLICY_MANAGED")).intValue()!=0)throw new IllegalStateException("Owned account image mismatch");}
            requireCount(db.queryForObject("SELECT COUNT(*) FROM ACCOUNT_PERMISSION WHERE ACCOUNT_ID IN (?,?)",Integer.class,p.developer,p.operator),0);
            requireCount(db.queryForObject("SELECT COUNT(*) FROM E3_ACCESS_GRANT WHERE ACTOR_ACCOUNT_ID IN (?,?) AND DATASET_ID<>?",Integer.class,p.developer,p.operator,p.dataset),0);
            var details=db.queryForList("SELECT AUDIT_ID,REQUEST_KEY,ACTOR_ACCOUNT_ID,TARGET_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,REASON_TEXT,GRANT_ID FROM ERP_EMP3_GRANT_AUDIT WHERE DATASET_ID=? FOR UPDATE",p.dataset);
            if(details.size()>2)throw new IllegalStateException("Unexpected owned audit count");
            Set<String> grantIds=new HashSet<>();
            for(var d:details){String request=d.get("REQUEST_KEY").toString();
                if(!Set.of(key(p.grantRequest),key(p.revokeRequest)).contains(request)||((Number)d.get("ACTOR_ACCOUNT_ID")).longValue()!=p.developer||((Number)d.get("TARGET_ACCOUNT_ID")).longValue()!=p.operator
                    ||!Objects.equals(d.get("CAPABILITY"),"HR_PROFILE_READ")||!Objects.equals(d.get("SCOPE_KIND"),"ORG")||!Objects.equals(d.get("ORG_ID"),p.org)||!Objects.equals(d.get("REASON_TEXT"),REASON))throw new IllegalStateException("Owned audit image mismatch");
                requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE ID=? AND EVENT_ID=? AND REQUEST_ID=? AND ACTOR_ID=? AND TARGET_ID=? AND DOMAIN='EMP3' AND ACTION='PERMISSIONS' AND RESULT='SUCCESS'",Integer.class,d.get("AUDIT_ID"),request,request,p.developer,p.operator),1);grantIds.add(d.get("GRANT_ID").toString());
            }
            requireCount(db.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE ACTOR_ID IN (?,?) OR TARGET_ID IN (?,?)",Integer.class,p.developer,p.operator,p.developer,p.operator),details.size());
            var grants=db.queryForList("SELECT ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO FROM E3_ACCESS_GRANT WHERE DATASET_ID=? FOR UPDATE",p.dataset);
            if(grants.size()>1)throw new IllegalStateException("Unexpected owned grant count");
            for(var g:grants){if(!grantIds.contains(g.get("ID").toString())||((Number)g.get("ACTOR_ACCOUNT_ID")).longValue()!=p.operator||!Objects.equals(g.get("CAPABILITY"),"HR_PROFILE_READ")||!Objects.equals(g.get("SCOPE_KIND"),"ORG")||!Objects.equals(g.get("ORG_ID"),p.org)
                    ||!Emp3Integrity.date(g.get("VALID_FROM")).equals(p.from)||!Emp3Integrity.date(g.get("VALID_TO")).equals(p.to))throw new IllegalStateException("Owned grant image mismatch");}
            // Validate parent images before ANY deletion. Unexpected children are blocked by existing FKs.
            var datasets=db.queryForList("SELECT NAME,KIND,GEN_VERSION,LOCK_VERSION,START_ON,END_ON,LATEST_AS_OF FROM E3_DATASET WHERE DATASET_ID=? FOR UPDATE",p.dataset);
            if(datasets.size()>1||datasets.stream().anyMatch(d->!Objects.equals(d.get("NAME"),"GC6 "+p.run)||!Objects.equals(d.get("KIND"),"SYNTHETIC")||!Objects.equals(d.get("GEN_VERSION"),"GC6")||((Number)d.get("LOCK_VERSION")).intValue()!=0
                ||!Emp3Integrity.date(d.get("START_ON")).equals(p.from)||!Emp3Integrity.date(d.get("END_ON")).equals(p.to)||!Emp3Integrity.date(d.get("LATEST_AS_OF")).equals(p.from.plusDays(1))))throw new IllegalStateException("Owned dataset image mismatch");
            var orgs=db.queryForList("SELECT ID,CODE,NAME,KIND,VALID_FROM,VALID_TO FROM E3_ORG WHERE DATASET_ID=? FOR UPDATE",p.dataset);
            if(orgs.size()>1||orgs.stream().anyMatch(o->!Objects.equals(o.get("ID"),p.org)||!Objects.equals(o.get("CODE"),p.org)||!Objects.equals(o.get("NAME"),"GC6 "+p.run)||!Objects.equals(o.get("KIND"),"DEPARTMENT")
                ||!Emp3Integrity.date(o.get("VALID_FROM")).equals(p.from)||!Emp3Integrity.date(o.get("VALID_TO")).equals(p.to)))throw new IllegalStateException("Owned organization image mismatch");
            for(var d:details){requireCount(db.update("DELETE FROM ERP_EMP3_GRANT_AUDIT WHERE AUDIT_ID=? AND REQUEST_KEY=? AND DATASET_ID=? AND ACTOR_ACCOUNT_ID=? AND TARGET_ACCOUNT_ID=?",d.get("AUDIT_ID"),d.get("REQUEST_KEY"),p.dataset,p.developer,p.operator),1);
                requireCount(db.update("DELETE FROM ERP_AUDIT_LOG WHERE ID=? AND EVENT_ID=? AND REQUEST_ID=? AND ACTOR_ID=? AND TARGET_ID=?",d.get("AUDIT_ID"),d.get("REQUEST_KEY"),d.get("REQUEST_KEY"),p.developer,p.operator),1);}
            for(var g:grants)requireCount(db.update("DELETE FROM E3_ACCESS_GRANT WHERE DATASET_ID=? AND ID=? AND ACTOR_ACCOUNT_ID=?",p.dataset,g.get("ID"),p.operator),1);
            requireCount(db.update("DELETE FROM E3_ORG WHERE DATASET_ID=? AND ID=? AND CODE=? AND NAME=?",p.dataset,p.org,p.org,"GC6 "+p.run),orgs.size());
            requireCount(db.update("DELETE FROM E3_DATASET WHERE DATASET_ID=? AND NAME=? AND GEN_VERSION='GC6'",p.dataset,"GC6 "+p.run),datasets.size());
            for(var a:accounts)requireCount(db.update("DELETE FROM ACCOUNT WHERE ID=? AND USERNAME=? AND PASSWORD=?",a.get("ID"),a.get("USERNAME"),"!GC6-NO-LOGIN-"+p.run),1);
            unchanged(db,p);
        });
        unchanged(db,p);Files.writeString(MANIFEST_ROOT.resolve(p.run+".cleaned"),"Owned rows removed; original digests unchanged",StandardCharsets.UTF_8);
    }

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods=false)
    @EnableAutoConfiguration
    @Import(Emp3GrantOracleIntegrationTest.Config.class)
    static class ProbeApp {
        @Bean DataSource dataSource(){return source;}
        @Bean PermissionEvents permissionEvents(){return new PermissionEvents(null,true);}
        @Bean Emp3Events emp3Events(JdbcTemplate db,PermissionEvents events){return new Emp3Events(new Emp3RevisionSource(db),events);}
        @Bean ProbeController probeController(PermissionEvents events,Emp3Policy policy){return new ProbeController(events,policy);}
        @Bean UserDetailsService noInteractiveLogins(){return name->{throw new UsernameNotFoundException("Interactive login disabled in isolated probe");};}
        @Bean SecurityFilterChain probeSecurity(HttpSecurity http,JdbcTemplate db)throws Exception {
            var repository=new HttpSessionSecurityContextRepository();
            var filter=new OncePerRequestFilter(){@Override protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)throws ServletException,IOException{
                if(!MessageDigest.isEqual(probeKey.getBytes(StandardCharsets.UTF_8),Objects.toString(request.getHeader("X-GC6-Key"),"").getBytes(StandardCharsets.UTF_8))){response.sendError(403);return;}
                var authentication=SecurityContextHolder.getContext().getAuthentication();
                if(authentication==null||!authentication.isAuthenticated()||!authentication.getName().equals(plan.operatorName)) {
                    requireCount(db.queryForObject("SELECT COUNT(*) FROM ACCOUNT WHERE ID=? AND USERNAME=? AND ROLE='OPERATOR' AND ENABLED=1 AND REGISTRATION_PENDING=0",Integer.class,plan.operator,plan.operatorName),1);
                    authenticate(plan.operatorName,"OPERATOR");repository.saveContext(SecurityContextHolder.getContext(),request,response);
                }
                chain.doFilter(request,response);
            }};
            return http.securityContext(c->c.securityContextRepository(repository)).authorizeHttpRequests(a->a.anyRequest().authenticated()).addFilterBefore(filter,UsernamePasswordAuthenticationFilter.class).build();
        }
    }
    @org.springframework.boot.test.context.TestComponent
    @RestController static class ProbeController {
        final PermissionEvents events;final Emp3Policy policy;ProbeController(PermissionEvents events,Emp3Policy policy){this.events=events;this.policy=policy;}
        @GetMapping("/gc6/events") SseEmitter events(HttpSession session){return events.subscribe(plan.operatorName,false,session);}
        @GetMapping("/gc6/access") Map<String,Object> access(){var scope=policy.require(plan.dataset,"HR_PROFILE_READ",LocalDate.now(),LocalDate.now().plusDays(1));return Map.of("allowed",scope.organizations().contains(plan.org));}
        @ExceptionHandler(AccessDeniedException.class) org.springframework.http.ResponseEntity<?> denied(){return org.springframework.http.ResponseEntity.status(403).build();}
    }
}
