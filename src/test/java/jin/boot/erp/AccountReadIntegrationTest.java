package jin.boot.erp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import jin.boot.erp.repository.AccountRepository;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "erp.bootstrap.enabled=false")
@Transactional(readOnly = true)
class AccountReadIntegrationTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired AccountRepository accounts;
    @Autowired jin.boot.erp.security.AccountPermissionAdminService permissionAdmin;
    @Autowired jin.boot.erp.security.RegistrationPendingStore registrations;

    @Test void existingAccountPasswordsAreBcryptWithoutExposingHashes() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var rows = accounts.findAll();
        long valid = rows.stream().filter(a -> a.getPassword() != null
                && a.getPassword().matches("\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}")).count();
        System.out.println("ACCOUNT rows=" + rows.size() + ", BCrypt rows=" + valid);
        assertThat(valid == rows.size()).as("All stored ACCOUNT passwords must have BCrypt format").isTrue();
    }
    @Test void permissionAdminReadQueriesMatchOracleWithoutChangingRows() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var summaries = permissionAdmin.accounts();
        assertThat(summaries.size()).isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM ACCOUNT", Integer.class));
        assertThat(permissionAdmin.permissions().size()).isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM PERMISSIONS", Integer.class));
        for (var summary : summaries) {
            long count = jdbc.queryForObject("SELECT COUNT(*) FROM ACCOUNT_PERMISSION WHERE ACCOUNT_ID = ?", Long.class, summary.id());
            assertThat(summary.permissionCount()).isEqualTo(count);
            assertThat(permissionAdmin.grants(summary.id()).permissions()).hasSize((int)count);
        }
    }
    @Test void registrationMigrationReadinessAndUsernameUniqueConstraintAreReadOnlyChecks() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        Integer constraints = jdbc.queryForObject("SELECT COUNT(*) FROM USER_CONSTRAINTS c JOIN USER_CONS_COLUMNS k ON c.CONSTRAINT_NAME = k.CONSTRAINT_NAME WHERE c.TABLE_NAME = 'ACCOUNT' AND c.CONSTRAINT_TYPE IN ('P','U') AND k.COLUMN_NAME = 'USERNAME' AND c.STATUS = 'ENABLED'", Integer.class);
        assertThat(constraints).isGreaterThan(0);
        Integer ready = jdbc.queryForObject("SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'REGISTRATION_PENDING'", Integer.class);
        if (ready == 1) registrations.requireReady();
        else org.assertj.core.api.Assertions.assertThatThrownBy(registrations::requireReady)
                .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
        System.out.println("Registration schema ready=" + (ready == 1));
        Integer readPolicy = jdbc.queryForObject("SELECT COUNT(*) FROM USER_TAB_COLUMNS WHERE TABLE_NAME = 'ACCOUNT' AND COLUMN_NAME = 'READ_POLICY_MANAGED'", Integer.class);
        System.out.println("User read policy schema ready=" + (readPolicy == 1));
    }
}
