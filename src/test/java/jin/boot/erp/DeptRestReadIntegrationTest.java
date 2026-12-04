package jin.boot.erp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import java.net.URI;
import java.net.http.*;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.context.annotation.Import(SecurityTestAccounts.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DeptRestReadIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    HttpResponse<String> get(String path) throws Exception {
        return SecurityTestAccounts.login(port).send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    @Test void readsOracleDepartmentsAsJsonAndReportsMissingDepartment() throws Exception {
        var mapper = new tools.jackson.databind.ObjectMapper();
        var all = get("/api/dept/selectAll");
        assertThat(all.statusCode()).isEqualTo(200);
        assertThat(all.headers().firstValue("content-type").orElse("")).contains("application/json");
        var rows = mapper.readTree(all.body());
        var ids = jdbc.queryForList("SELECT DEPTNO FROM DEPT ORDER BY DEPTNO", Integer.class);
        assertThat(rows.size()).isEqualTo(ids.size());
        for (int i = 0; i < ids.size(); i++) {
            assertThat(rows.get(i).get("deptno").asInt()).isEqualTo(ids.get(i));
            var one = get("/api/dept/select/" + ids.get(i));
            assertThat(one.statusCode()).isEqualTo(200);
            assertThat(mapper.readTree(one.body())).isEqualTo(rows.get(i));
        }
        int missing = 1;
        while (ids.contains(missing)) missing++;
        assertThat(get("/api/dept/select/" + missing).statusCode()).isEqualTo(404);
    }
}
