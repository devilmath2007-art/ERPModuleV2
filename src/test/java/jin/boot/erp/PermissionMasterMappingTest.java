package jin.boot.erp;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jin.boot.erp.entity.Permission;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "erp.bootstrap.enabled=false")
@Transactional(readOnly = true)
class PermissionMasterMappingTest {
    @PersistenceContext EntityManager entities;
    @Autowired JdbcTemplate jdbc;

    @Test void mapsExistingOracleMasterWithoutWritingOrConsumingIdentity() {
        jdbc.execute("SET TRANSACTION READ ONLY");
        var rows = entities.createQuery("select p from Permission p", Permission.class).getResultList();
        assertThat(rows.size()).isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM PERMISSIONS", Integer.class));
    }
}
