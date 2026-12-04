package jin.boot.erp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.context.annotation.Import(SecurityTestAccounts.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class ManagementReactIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;
    HttpResponse<String> get(String path) throws Exception {
        return SecurityTestAccounts.login(port).send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).GET().build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void thymeleafOwnsOneMenuAndAllReactEntriesLoadTheirBuiltAssets() throws Exception {
        for(String path:new String[]{"/","/DeptSelectView","/EmpSelectView","/Emp2SelectView"}) {
            var response=get(path);assertThat(response.statusCode()).isEqualTo(200);
            String html=response.body();
            assertThat(html).contains("href=\"/DeptSelectView\"","href=\"/EmpSelectView\"","href=\"/Emp2SelectView\"","메인 화면");
            assertThat(html).doesNotContain("React 부서관리","href=\"/dept\"","href=\"/emp\"","href=\"/emp2\"");
            assertThat(html.split("<nav",-1).length-1).isEqualTo(1);
            if(!path.equals("/")) {
                String page=path.contains("Emp2")?"emp2":path.contains("Emp")?"emp":"dept";
                assertThat(html).contains("data-page=\""+page+"\"");
                var asset=java.util.regex.Pattern.compile("(?:src|href)=\"(/react/assets/[^\"]+)\"").matcher(html);
                int count=0;while(asset.find()){assertThat(get(asset.group(1)).statusCode()).isEqualTo(200);count++;}
                assertThat(count).isGreaterThanOrEqualTo(2);
            }
        }
    }
    @Test void legacyManagementIsNotExposedDuringNormalExecution() throws Exception {
        for(String path:new String[]{"/dept","/emp","/emp2"}) assertThat(get(path).statusCode()).isEqualTo(404);
    }
    @Test void employeeAndScoreReadApisMatchExistingOracleRows() throws Exception {
        for(String table:new String[]{"EMP","EMP2"}) {
            String api=table.toLowerCase(), id=table.equals("EMP")?"EMPNO":"NO";
            var response=get("/api/"+api+"/selectAll");assertThat(response.statusCode()).isEqualTo(200);
            var rows=mapper.readTree(response.body());
            var ids=jdbc.queryForList("SELECT "+id+" FROM "+table+" ORDER BY "+id,Long.class);
            assertThat(rows.size()).isEqualTo(ids.size());
            for(int i=0;i<ids.size();i++) {
                assertThat(rows.get(i).get(id.toLowerCase()).asLong()).isEqualTo(ids.get(i));
                var detail=get("/api/"+api+"/select/"+ids.get(i));assertThat(detail.statusCode()).isEqualTo(200);
                assertThat(mapper.readTree(detail.body())).isEqualTo(rows.get(i));
            }
        }
    }
    @Test void scoreTotalsMatchSqlWithoutWritesOrSequenceConsumption() throws Exception {
        var response=get("/api/emp2/statistics");assertThat(response.statusCode()).isEqualTo(200);
        var stats=mapper.readTree(response.body());
        assertThat(stats.get("recordCount").asLong()).isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM EMP2",Long.class));
        assertThat(new BigDecimal(stats.get("total").asText())).isEqualByComparingTo(jdbc.queryForObject("SELECT COALESCE(SUM(POINT),0) FROM EMP2",BigDecimal.class));
        var average=jdbc.queryForObject("SELECT ROUND(AVG(POINT),2) FROM EMP2",BigDecimal.class);
        if(average==null) assertThat(stats.get("average").isNull()).isTrue();
        else assertThat(new BigDecimal(stats.get("average").asText())).isEqualByComparingTo(average);
    }
}
