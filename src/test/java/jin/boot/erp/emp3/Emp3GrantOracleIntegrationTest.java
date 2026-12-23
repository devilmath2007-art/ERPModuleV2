package jin.boot.erp.emp3;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.sql.DataSource;
import jakarta.persistence.EntityManagerFactory;
import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.security.Emp3GrantAdminPolicy;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.*;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.AbstractDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.event.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

/** Opt-in real JDBC/JPA, no Boot server, DDL, bootstrap or independent audit transaction. */
@EnabledIfEnvironmentVariable(named="ERP_GRANT_ORACLE_IT", matches="true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Emp3GrantOracleIntegrationTest {
    private static final Set<String> CAPS=Set.of("HR_PROFILE_READ","HR_PROFILE_WRITE","COMPENSATION_READ",
            "COMPENSATION_WRITE","LABOR_COST_READ","LABOR_COST_WRITE","APPRAISAL_READ","APPRAISAL_WRITE",
            "APPRAISAL_MODEL_WRITE","APPRAISAL_MODEL_APPROVE","APPRAISAL_REVIEW","APPRAISAL_RELEASE",
            "APPRAISAL_CONTRIBUTION_APPROVE");
    private AnnotationConfigApplicationContext context;
    private JdbcTemplate db;
    private TransactionTemplate transaction;
    private Emp3AccessGrantAdminService service;
    private FaultAudit audit;
    private Recorder events;
    private List<String> baseline;
    private final LocalDate from=LocalDate.now().minusDays(2),to=LocalDate.now().plusYears(1);

    @BeforeAll void prepare() throws Exception {
        // No connection is opened until both the class gate and explicit write-scope acknowledgement pass.
        assertThat(System.getenv("ERP_GRANT_ORACLE_IT_APPROVAL"))
                .as("Separate approval required: temporary fixtures, rollback-only writes and audit sequence gaps")
                .isEqualTo("ROLLBACK_FIXTURES_AND_SEQUENCE_GAPS");
        assertThat(java.nio.file.Path.of(System.getProperty("user.dir")).toRealPath().toString()
                .replace('\\','/')).isEqualToIgnoringCase("C:/ERPModuleV2-GrantTest");
        var raw=new DriverManagerDataSource();
        raw.setDriverClassName("oracle.jdbc.OracleDriver");
        raw.setUrl(required("DB_URL"));raw.setUsername(required("DB_USERNAME"));raw.setPassword(required("DB_PASSWORD"));
        var properties=new Properties();properties.setProperty("oracle.net.CONNECT_TIMEOUT","5000");
        properties.setProperty("oracle.jdbc.ReadTimeout","15000");raw.setConnectionProperties(properties);
        var guarded=new RollbackOnlyDataSource(raw);
        db=new JdbcTemplate(guarded);db.setQueryTimeout(10);
        assertThat(db.queryForObject("SELECT SYS_CONTEXT('USERENV','CURRENT_SCHEMA') FROM DUAL",String.class)).isEqualTo("SCOTT");
        assertThat(db.queryForObject("SELECT SYS_CONTEXT('USERENV','CON_NAME') FROM DUAL",String.class)).isEqualTo("FREEPDB1");
        try(var connection=guarded.getConnection()) {
            assertThat(connection.getMetaData().getDatabaseProductVersion().toLowerCase(Locale.ROOT)).contains("26ai");
        }
        // Fail before fixture writes if the agreed baseline or account approval schema changed.
        assertThat(db.queryForObject("SELECT COUNT(*) FROM E3_ACCESS_GRANT",Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT",Integer.class)).isEqualTo(17);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME='ACCOUNT' AND COLUMN_NAME IN ('ID','USERNAME','PASSWORD','ROLE','ENABLED','REGISTRATION_PENDING','READ_POLICY_MANAGED')",Integer.class)).isEqualTo(7);
        baseline=snapshot();
        context=new AnnotationConfigApplicationContext();
        context.registerBean("dataSource",DataSource.class,()->guarded);
        context.register(Config.class);context.refresh();
        db=context.getBean(JdbcTemplate.class);service=context.getBean(Emp3AccessGrantAdminService.class);
        audit=context.getBean(FaultAudit.class);events=context.getBean(Recorder.class);
        transaction=new TransactionTemplate(context.getBean(PlatformTransactionManager.class));transaction.setTimeout(30);
    }

    @AfterAll void close() { SecurityContextHolder.clearContext();if(context!=null)context.close(); }
    private static String required(String name) {
        var value=System.getenv(name);if(value==null||value.isBlank())throw new IllegalStateException("Required test environment missing: "+name);return value;
    }
    private record Fixture(String dataset,String organization,long developer,long operator,long user,String developerName,String operatorName,String userName) {}
    private Fixture seed() {
        assertThat(Boolean.TRUE.equals(db.execute((org.springframework.jdbc.core.ConnectionCallback<Boolean>)c->!c.getAutoCommit())))
                .as("Fixture JDBC must join the real JPA transaction before any insert").isTrue();
        String suffix=UUID.randomUUID().toString().replace("-","").substring(0,16);
        String dataset="GT12_"+suffix,org="GT12_ORG";
        long base=900_000_000_000L+java.util.concurrent.ThreadLocalRandom.current().nextLong(100_000_000_000L);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM ACCOUNT WHERE ID BETWEEN ? AND ?",Integer.class,base,base+2)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM E3_DATASET WHERE DATASET_ID=?",Integer.class,dataset)).isZero();
        String dev="gt12_"+suffix+"_dev",op="gt12_"+suffix+"_op",user="gt12_"+suffix+"_user";
        for(var a:List.of(new Object[]{base,dev,"DEVELOPER"},new Object[]{base+1,op,"OPERATOR"},new Object[]{base+2,user,"USER"})) {
            // Explicit IDs avoid ACCOUNT_SEQ. Non-BCrypt sentinel is not a usable login credential.
            db.update("INSERT INTO ACCOUNT (ID,USERNAME,PASSWORD,ROLE,ENABLED,REGISTRATION_PENDING,READ_POLICY_MANAGED) VALUES (?,?,?,?,1,0,0)",a[0],a[1],"!GT12-NO-LOGIN-"+suffix,a[2]);
        }
        db.update("INSERT INTO E3_DATASET (DATASET_ID,NAME,KIND,START_ON,END_ON,GEN_VERSION,LOCK_VERSION,LATEST_AS_OF) VALUES (?,?,'SYNTHETIC',?,?,?,0,?)",
                dataset,"GT12 rollback fixture",java.sql.Date.valueOf(from.minusYears(1)),java.sql.Date.valueOf(to.plusYears(1)),"GT12",java.sql.Date.valueOf(LocalDate.now()));
        db.update("INSERT INTO E3_ORG (DATASET_ID,ID,CODE,NAME,KIND,VALID_FROM,VALID_TO) VALUES (?,?,?,?,'DEPARTMENT',?,?)",
                dataset,org,org,"GT12 rollback organization",java.sql.Date.valueOf(from.minusYears(1)),java.sql.Date.valueOf(to.plusYears(1)));
        return new Fixture(dataset,org,base,base+1,base+2,dev,op,user);
    }
    private void auth(String name,String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(name,"unused",List.of(new SimpleGrantedAuthority("ROLE_"+role))));
    }
    private String revision(Fixture f) { return service.list(f.operator,f.dataset).get("revision").toString(); }
    private Emp3AccessGrantAdminService.Batch batch(Fixture f,List<Emp3AccessGrantAdminService.BatchItem> changes) {
        return new Emp3AccessGrantAdminService.Batch(f.dataset,changes,"GT12 rollback validation",UUID.randomUUID().toString(),revision(f));
    }
    private List<Emp3AccessGrantAdminService.BatchItem> grants(Fixture f) {
        return CAPS.stream().sorted().map(cap->new Emp3AccessGrantAdminService.BatchItem("GRANT",null,cap,f.organization,from,to)).toList();
    }
    @SuppressWarnings("unchecked") private List<Emp3AccessGrantAdminService.Grant> rows(Map<String,Object> result) {
        return (List<Emp3AccessGrantAdminService.Grant>)result.get("grants");
    }
    private void rolledBack(Consumer<Fixture> action) {
        audit.configure(0);events.published.set(0);events.delivered.set(0);
        Fixture[] fixture=new Fixture[1];
        try {
            transaction.executeWithoutResult(status->{status.setRollbackOnly();fixture[0]=seed();action.accept(fixture[0]);});
        } finally {
            SecurityContextHolder.clearContext();
            // Compare digests, never print account fields, password hashes, CLOBs or old audit contents.
            assertThat(snapshot().equals(baseline)).as("Existing accounts/grants/audit images unchanged after rollback").isTrue();
            if(fixture[0]!=null) {
                var f=fixture[0];
                assertThat(db.queryForObject("SELECT COUNT(*) FROM E3_DATASET WHERE DATASET_ID=?",Integer.class,f.dataset)).isZero();
                assertThat(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT WHERE DATASET_ID=?",Integer.class,f.dataset)).isZero();
                assertThat(db.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE ACTOR_ID=? OR TARGET_ID=?",Integer.class,f.developer,f.operator)).isZero();
            }
            assertThat(events.delivered.get()).as("Rolled-back changes must not deliver AFTER_COMMIT notification").isZero();
        }
    }

    @Test void allCapabilitiesRolesReplayRevisionPeriodEditRevokeAndAuditStayInOneRollbackBoundary() {
        rolledBack(f->{
            auth(f.operatorName,"OPERATOR");assertThatThrownBy(()->service.options(f.dataset)).isInstanceOf(AccessDeniedException.class);
            auth(f.userName,"USER");assertThatThrownBy(()->service.options(f.dataset)).isInstanceOf(AccessDeniedException.class);
            auth(f.developerName,"DEVELOPER");
            assertThat(new HashSet<>((List<?>)service.options(f.dataset).get("capabilities"))).isEqualTo(CAPS);
            assertThatThrownBy(()->service.list(f.user,f.dataset)).isInstanceOf(AccessDeniedException.class);
            var request=batch(f,grants(f));var response=service.batch(f.operator,request);
            assertThat(rows(response)).hasSize(13);assertThat(rows(response).stream().map(Emp3AccessGrantAdminService.Grant::capability).collect(java.util.stream.Collectors.toSet())).isEqualTo(CAPS);
            assertThat(events.published.get()).isEqualTo(1);assertThat(events.delivered.get()).isZero();
            assertThat(service.batch(f.operator,request).get("replayed")).isEqualTo(true);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT WHERE DATASET_ID=?",Integer.class,f.dataset)).isEqualTo(13);
            var changed=new Emp3AccessGrantAdminService.Batch(f.dataset,List.of(grants(f).getFirst()),"GT12 different request",request.requestId(),revision(f));
            assertThatThrownBy(()->service.batch(f.operator,changed)).isInstanceOf(ResponseStatusException.class);
        });
        // Expected rejected mutations above mark the joined Spring transaction rollback-only;
        // period/revoke assertions therefore use a fresh fixture transaction below.
        rolledBack(f->{
            auth(f.developerName,"DEVELOPER");var response=service.batch(f.operator,batch(f,grants(f)));
            var hr=rows(response).stream().filter(g->g.capability().equals("HR_PROFILE_READ")).findFirst().orElseThrow();
            response=service.batch(f.operator,batch(f,List.of(new Emp3AccessGrantAdminService.BatchItem("EDIT_PERIOD",hr.id(),null,null,from.minusDays(1),to.plusDays(1)))));
            var edited=rows(response).stream().filter(g->g.id().equals(hr.id())).findFirst().orElseThrow();
            assertThat(edited.validFrom()).isEqualTo(from.minusDays(1));assertThat(edited.validTo()).isEqualTo(to.plusDays(1));
            auth(f.operatorName,"OPERATOR");assertThat(context.getBean(Emp3Policy.class).require(f.dataset,"HR_PROFILE_READ",LocalDate.now(),LocalDate.now().plusDays(1)).organizations()).containsExactly(f.organization);
            auth(f.developerName,"DEVELOPER");response=service.batch(f.operator,batch(f,List.of(new Emp3AccessGrantAdminService.BatchItem("REVOKE",hr.id(),null,null,null,null))));
            auth(f.operatorName,"OPERATOR");assertThatThrownBy(()->context.getBean(Emp3Policy.class).require(f.dataset,"HR_PROFILE_READ",LocalDate.now(),LocalDate.now().plusDays(1))).isInstanceOf(AccessDeniedException.class);
            auth(f.developerName,"DEVELOPER");
            var remaining=rows(response).stream().map(g->new Emp3AccessGrantAdminService.BatchItem("REVOKE",g.id(),null,null,null,null)).toList();
            assertThat(rows(service.batch(f.operator,batch(f,remaining)))).isEmpty();
            int detail=db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT WHERE DATASET_ID=?",Integer.class,f.dataset);
            int matched=db.queryForObject("SELECT COUNT(*) FROM ERP_EMP3_GRANT_AUDIT D JOIN ERP_AUDIT_LOG H ON H.ID=D.AUDIT_ID AND H.REQUEST_ID=D.REQUEST_KEY AND H.EVENT_ID=D.REQUEST_KEY AND H.ACTOR_ID=D.ACTOR_ACCOUNT_ID AND H.TARGET_ID=D.TARGET_ACCOUNT_ID WHERE D.DATASET_ID=? AND H.DOMAIN='EMP3' AND H.ACTION='PERMISSIONS' AND H.RESULT='SUCCESS'",Integer.class,f.dataset);
            assertThat(detail).isEqualTo(28);assertThat(matched).isEqualTo(detail);
        });
    }

    @Test void staleRevisionAndOracleFailureNeverLeavePartialGrantOrAuditRows() {
        rolledBack(f->{
            auth(f.developerName,"DEVELOPER");var request=batch(f,grants(f));service.batch(f.operator,request);
            var stale=new Emp3AccessGrantAdminService.Batch(f.dataset,List.of(new Emp3AccessGrantAdminService.BatchItem("REVOKE",rows(service.list(f.operator,f.dataset)).getFirst().id(),null,null,null,null)),"GT12 stale revision",UUID.randomUUID().toString(),request.revision());
            assertThatThrownBy(()->service.batch(f.operator,stale)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(409));
            assertThat(rows(service.list(f.operator,f.dataset))).hasSize(13);
        });
        assertThatThrownBy(()->rolledBack(f->{
            auth(f.developerName,"DEVELOPER");audit.configure(2);service.batch(f.operator,batch(f,grants(f)));
        })).isInstanceOf(DataAccessException.class);
    }

    private List<String> snapshot() {
        return List.of(digest("SELECT * FROM ACCOUNT ORDER BY ID"),digest("SELECT * FROM E3_ACCESS_GRANT ORDER BY DATASET_ID,ID"),
                digest("SELECT * FROM ERP_EMP3_GRANT_AUDIT ORDER BY AUDIT_ID"),
                digest("SELECT H.* FROM ERP_AUDIT_LOG H JOIN ERP_EMP3_GRANT_AUDIT D ON D.AUDIT_ID=H.ID ORDER BY H.ID"));
    }
    private String digest(String sql) {
        return db.query(sql,(org.springframework.jdbc.core.ResultSetExtractor<String>)r->{
            try {var hash=MessageDigest.getInstance("SHA-256");while(r.next())for(int i=1;i<=r.getMetaData().getColumnCount();i++) {
                String value=r.getString(i);byte[] bytes=(value==null?"NULL":value.length()+":"+value).getBytes(StandardCharsets.UTF_8);hash.update(bytes);hash.update((byte)0);
            }return HexFormat.of().formatHex(hash.digest());}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        });
    }

    static class FaultAudit extends Emp3GrantAudit {
        final JdbcTemplate jdbc;int calls,failAt;
        FaultAudit(JdbcTemplate db){super(db);jdbc=db;}
        public void configure(int failAt){calls=0;this.failAt=failAt;}
        @Override @Transactional(propagation=Propagation.MANDATORY) public long append(Change change) {
            long id=super.append(change);if(++calls==failAt)jdbc.queryForObject("SELECT 1/0 FROM DUAL",Integer.class);return id;
        }
    }
    static class Recorder {
        final AtomicInteger published=new AtomicInteger(),delivered=new AtomicInteger();
        @EventListener public void published(Emp3Events.GrantChanged e){published.incrementAndGet();}
        @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT) public void delivered(Emp3Events.GrantChanged e){delivered.incrementAndGet();}
    }
    @Configuration(proxyBeanMethods=false)
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses=AccountRepository.class)
    static class Config {
        @Bean LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource ds) {
            var factory=new LocalContainerEntityManagerFactoryBean();factory.setDataSource(ds);factory.setPackagesToScan(Account.class.getPackageName());
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto","none",
                    "jakarta.persistence.schema-generation.database.action","none","hibernate.dialect","org.hibernate.dialect.OracleDialect",
                    "hibernate.boot.allow_jdbc_metadata_access",false,"hibernate.show_sql",false));return factory;
        }
        @Bean PlatformTransactionManager transactionManager(EntityManagerFactory emf,DataSource ds){var manager=new JpaTransactionManager(emf);manager.setDataSource(ds);return manager;}
        @Bean JdbcTemplate jdbcTemplate(DataSource ds){var jdbc=new JdbcTemplate(ds);jdbc.setQueryTimeout(10);return jdbc;}
        @Bean Emp3GrantAdminPolicy admin(JdbcTemplate db){return new Emp3GrantAdminPolicy(db);}
        @Bean Emp3Policy policy(JdbcTemplate db){return new Emp3Policy(db);}
        @Bean FaultAudit audit(JdbcTemplate db){return new FaultAudit(db);}
        @Bean Recorder recorder(){return new Recorder();}
        @Bean Emp3AccessGrantAdminService grants(JdbcTemplate db,AccountRepository accounts,Emp3GrantAdminPolicy admin,FaultAudit audit,ApplicationEventPublisher events){return new Emp3AccessGrantAdminService(db,accounts,admin,audit,events);}
    }
    /** commit, including an unexpected REQUIRES_NEW commit, is never permitted. */
    static class RollbackOnlyDataSource extends AbstractDataSource {
        final DataSource delegate;RollbackOnlyDataSource(DataSource delegate){this.delegate=delegate;}
        @Override public Connection getConnection() throws SQLException{return guard(delegate.getConnection());}
        @Override public Connection getConnection(String u,String p)throws SQLException{return guard(delegate.getConnection(u,p));}
        private Connection guard(Connection connection) {
            boolean[] rolledBack={false};
            return (Connection)Proxy.newProxyInstance(Connection.class.getClassLoader(),new Class<?>[]{Connection.class},(proxy,method,args)->{
                if(method.getName().equals("commit"))throw new SQLNonTransientException("Commit forbidden in rollback-only integration test");
                if(method.getName().equals("setAutoCommit")&&Boolean.TRUE.equals(args[0])&&!connection.getAutoCommit()&&!rolledBack[0])
                    throw new SQLNonTransientException("Implicit commit forbidden before rollback");
                if(method.getName().equals("close")&&!connection.isClosed()&&!connection.getAutoCommit())connection.rollback();
                if(method.getName().equals("unwrap")) {if(args[0]==Connection.class)return proxy;throw new SQLException("Native connection escape forbidden");}
                if(method.getName().equals("isWrapperFor"))return args[0]==Connection.class;
                try{var result=method.invoke(connection,args);if(method.getName().equals("rollback"))rolledBack[0]=true;
                    if(method.getName().equals("setAutoCommit")&&Boolean.FALSE.equals(args[0]))rolledBack[0]=false;return result;
                }catch(InvocationTargetException e){throw e.getCause();}
            });
        }
    }
}
