package jin.boot.erp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.URI;
import java.net.http.*;
import static org.assertj.core.api.Assertions.assertThat;

@org.springframework.context.annotation.Import(SecurityTestAccounts.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "hr.legacy-views-enabled=true")
class ManagementPagesIntegrationTest {
    @LocalServerPort int port;
    @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    HttpClient client;

    String get(String path) throws Exception {
        if (client == null) client = SecurityTestAccounts.login(port);
        var response = client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    @Test void departmentPagesRenderAndHandleMissingId() throws Exception {
        assertThat(get("/dept")).contains("부서 관리", "href=\"/dept/new\"");
        assertThat(get("/dept/10")).contains("부서 상세");
        assertThat(get("/dept/100")).contains("해당 부서가 없습니다.");
        assertThat(get("/dept/new")).contains("부서 등록", "data-max-bytes=\"14\"");
        assertThat(get("/dept/new")).contains("data-check-url=\"/dept/check\"", "inputmode=\"numeric\"");
        assertThat(get("/dept/10/edit")).contains("부서 수정", "readonly");
        assertThat(get("/dept/10/edit")).doesNotContain("data-check-url");
        assertThat(get("/dept/check?deptno=10")).isEqualTo("{\"exists\":true}");
    }

    @Test void employeePagesRenderAndHandleMissingId() throws Exception {
        assertThat(get("/emp")).contains("사원 관리", "href=\"/emp/");
        assertThat(get("/emp/7369")).contains("사원 상세");
        assertThat(get("/emp/10000")).contains("해당 사원이 없습니다.");
        assertThat(get("/emp/new")).contains("사원 등록", "name=\"deptno\"");
        assertThat(get("/emp/7369/edit")).contains("사원 수정");
    }

    @Test void scoresAndRegistrationFormRenderForCurrentData() throws Exception {
        var ids = jdbc.queryForList("SELECT NO FROM EMP2 ORDER BY NO", Long.class);
        String list = get("/emp2");
        if (ids.isEmpty()) assertThat(list).contains("등록된 점수가 없습니다.");
        else {
            assertThat(list).doesNotContain("등록된 점수가 없습니다.");
            for (Long id : ids) {
                assertThat(list).contains("href=\"/emp2/" + id + "\"");
                String detail = get("/emp2/" + id);
                assertThat(detail).contains("<dd>" + id + "</dd>", "점수 상세").doesNotContain("해당 점수가 없습니다.");
                String name = jdbc.queryForObject("SELECT NAME FROM EMP2 WHERE NO = ?", String.class, id);
                if (name != null) assertThat(org.springframework.web.util.HtmlUtils.htmlUnescape(detail))
                        .contains(org.springframework.web.util.HtmlUtils.htmlUnescape(
                                org.springframework.web.util.HtmlUtils.htmlEscape(name)));
            }
        }
        long missing = 1L;
        while (ids.contains(missing)) missing++;
        assertThat(get("/emp2/" + missing)).contains("해당 점수가 없습니다.");
        assertThat(get("/emp2/new")).contains("번호는 자동 생성됩니다.", "name=\"point\"");
        String statistics = get("/emp2/statistics");
        assertThat(statistics).contains("조회 기록: <span>" + ids.size() + "</span>건");
        var total = jdbc.queryForObject("SELECT COALESCE(SUM(POINT), 0) FROM EMP2", java.math.BigDecimal.class);
        assertThat(statistics).contains("전체 합계: <span>" + total.toPlainString() + "</span>");
        if (ids.isEmpty()) assertThat(statistics).contains("데이터 없음", "결과 없음");
        else assertThat(statistics).doesNotContain("<p>결과 없음</p>");
        assertThat(get("/emp2?start=2026-10-31&end=2026-10-01")).contains("시작일은 종료일 이후일 수 없습니다.");
        assertThat(get("/emp2/statistics?threshold=invalid")).contains("기준 점수 형식을 확인하세요.");
        // A zero threshold cannot match a nonnegative average; no database writes are needed.
        assertThat(get("/emp2/statistics?basis=average&threshold=0&start=2026-10-01&end=2026-10-31")).contains("결과 없음");
        assertThat(get("/emp2/upload")).contains("한 행이라도 오류가 있으면 전체 취소");
    }

    @Test void homeLinksAllManagementPagesAndEveryAvailablePageReturnsHome() throws Exception {
        assertThat(get("/")).contains("부서 관리 열기", "사원 관리 열기", "점수 관리 열기");
        for (String path : new String[]{"/dept","/dept/10","/dept/new","/dept/10/edit","/emp","/emp/7369","/emp/new","/emp/7369/edit","/emp2","/emp2/1","/emp2/new","/emp2/statistics","/emp2/upload"}) {
            assertThat(get(path)).contains("href=\"/\">메인 화면</a>");
        }
        assertThat(get("/css/style.css")).contains(".menu-grid");
    }
}
