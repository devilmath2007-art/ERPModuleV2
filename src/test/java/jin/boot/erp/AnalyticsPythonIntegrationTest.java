package jin.boot.erp;

import jin.boot.erp.analytics.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

/** Explicit opt-in; requires script-managed Python. Existing Oracle rows are SELECT-only. */
@EnabledIfEnvironmentVariable(named="ERP_ANALYTICS_INTEGRATION",matches="true")
@SpringBootTest(properties="ERP_ANALYTICS_ENABLED=true")
class AnalyticsPythonIntegrationTest {
    @Autowired AnalyticsService service;@Autowired JdbcTemplate jdbc;
    @Test void javaOracleReadAndRealPythonAgreeWithoutNamesOrWrites() {
        var result=service.distribution(null,null,1_000_000_000L);
        var distribution=(tools.jackson.databind.JsonNode)result.get("distribution");
        long valid=jdbc.queryForObject("SELECT COUNT(POINT) FROM EMP2",Long.class);
        assertThat(distribution.get("validCount").asLong()).isEqualTo(valid);
        assertThat(distribution.get("buckets").get(0).get("count").asLong()).isEqualTo(valid);
        assertThat(distribution.toString()).doesNotContain("name","username","password","DB_");
    }
}
