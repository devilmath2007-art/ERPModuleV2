package jin.boot.erp;

import jin.boot.erp.audit.*;
import java.time.*;
import java.util.*;
import java.net.*;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;
import static jin.boot.erp.audit.AuditEntry.*;

/** Writes only the newly approved audit table. Never creates/changes business or account data. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="erp.audit.enabled=true")
@Import(SecurityTestAccounts.class)
// Existing audit persistence tests commit rows; require an explicit write-test opt-in.
// Ordinary regression reuses their last approved result instead of writing shared Oracle.
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="ERP_AUDIT_WRITE_INTEGRATION",matches="true")
class AuditReadIntegrationTest {
    @Autowired AuditStore store; @Autowired JdbcTemplate jdbc; @Autowired PlatformTransactionManager manager;
    @LocalServerPort int port;
    @Test void approvedNewTablePersistsUniqueEventsAndReadFilters() {
        var event=new AuditEntry(UUID.randomUUID().toString(),OffsetDateTime.now(ZoneOffset.UTC),null,Domain.EMP2,Action.CSV_IMPORT,null,Result.SUCCESS,Reason.NONE,UUID.randomUUID().toString(),2L);
        store.append(event);store.append(event);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE EVENT_ID=?",Integer.class,event.eventId())).isEqualTo(1);
        var page=new AuditController(jdbc).list(0,25,null,null,Domain.EMP2,Action.CSV_IMPORT,Result.SUCCESS,null);
        assertThat((Long)page.get("total")).isGreaterThan(0);
        assertThatThrownBy(()->new AuditController(jdbc).list(0,101,null,null,null,null,null,null)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
    @Test void auditWriteUsesIndependentTransactionAndRollbackHasNoAudit() {
        var trail=new AuditTrail(store,jdbc);long before=jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG",Long.class);
        var tx=new TransactionTemplate(manager);
        tx.executeWithoutResult(s->{trail.success(Domain.EMP,Action.UPDATE,null);s.setRollbackOnly();});
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG",Long.class)).isEqualTo(before);
        tx.executeWithoutResult(s->trail.success(Domain.EMP,Action.UPDATE,null));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG",Long.class)).isEqualTo(before+1);
    }
    @Test void developerOnlyReadAndNoWriteEndpoint() throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/admin/audit")).GET().build();
        assertThat(HttpClient.newHttpClient().send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(401);
        assertThat(SecurityTestAccounts.login(port,false,"user-read-test").send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        var developer=SecurityTestAccounts.login(port);
        assertThat(developer.send(request,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);
        assertThat(developer.send(HttpRequest.newBuilder(request.uri()).DELETE().build(),HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
    }
    @Test void csrfRejectedLoginIsNeverRecordedAsSuccessForAnExistingSession() throws Exception {
        var developer=SecurityTestAccounts.login(port);
        long before=jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE DOMAIN='AUTH' AND ACTION='LOGIN' AND RESULT='SUCCESS'",Long.class);
        var rejected=HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/login"))
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        assertThat(developer.send(rejected,HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(403);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG WHERE DOMAIN='AUTH' AND ACTION='LOGIN' AND RESULT='SUCCESS'",Long.class)).isEqualTo(before);
    }
}
