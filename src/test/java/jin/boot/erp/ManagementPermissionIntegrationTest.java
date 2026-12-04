package jin.boot.erp;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.assertThat;

/** 실제 HTTP/Thymeleaf 검증. 로그인 계정과 권한은 모의 Repository로 제공하고 DB 쓰기는 하지 않는다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "erp.bootstrap.enabled=false")
@Import(SecurityTestAccounts.class)
class ManagementPermissionIntegrationTest {
    @LocalServerPort int port;
    HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    void onlyDeptLinks(String html) {
        assertThat(html).contains("href=\"/DeptSelectView\"").doesNotContain("href=\"/EmpSelectView\"", "href=\"/Emp2SelectView\"");
    }

    @Test void deptReadOperatorSeesOnlyDepartmentMenusAndCannotOpenOtherDirectUrls() throws Exception {
        var client = SecurityTestAccounts.login(port, false, "operator-read-test");
        String home = get(client, "/").body();
        onlyDeptLinks(home);
        assertThat(home).contains("data-domain-description=\"DEPT\"")
                .doesNotContain("data-domain-description=\"EMP\"", "data-domain-description=\"EMP2\"", "<link rel=\"stylesheet\" href=\"/react/");
        var script = java.util.regex.Pattern.compile("<script type=\"module\" src=\"(/react/assets/[^\"]+)\"").matcher(home);
        assertThat(script.find()).isTrue();
        var asset = get(client, script.group(1));
        assertThat(asset.statusCode()).isEqualTo(200);
        assertThat(asset.body()).contains("data-domain-description");
        var dept = get(client, "/DeptSelectView");
        assertThat(dept.statusCode()).isEqualTo(200); onlyDeptLinks(dept.body());
        for (String path : new String[]{"/EmpSelectView", "/Emp2SelectView"}) assertThat(get(client, path).statusCode()).isEqualTo(403);
        var identity = new tools.jackson.databind.ObjectMapper().readTree(get(client, "/api/auth/me").body());
        assertThat(identity.get("username").asText()).isEqualTo("operator-read-test");
        assertThat(identity.get("role").asText()).isEqualTo("OPERATOR");
        assertThat(identity.get("permissions").size()).isEqualTo(1);
        assertThat(identity.get("permissions").get(0).asText()).isEqualTo("DEPT_READ");
    }

    @ParameterizedTest @ValueSource(strings = {"security-test", "user-read-test"})
    void developerAndUserKeepAllDomainMenusWithoutSyntheticPermissions(String username) throws Exception {
        var client = SecurityTestAccounts.login(port, false, username);
        for (String path : new String[]{"/", "/DeptSelectView", "/EmpSelectView", "/Emp2SelectView"}) {
            var response = get(client, path);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("href=\"/DeptSelectView\"", "href=\"/EmpSelectView\"", "href=\"/Emp2SelectView\"");
        }
        var identity = new tools.jackson.databind.ObjectMapper().readTree(get(client, "/api/auth/me").body());
        assertThat(identity.get("permissions").size()).isEqualTo(username.equals("user-read-test") ? 3 : 0);
        var admin = get(client, "/AccountPermissionsView");
        assertThat(admin.statusCode()).isEqualTo(username.equals("security-test") ? 200 : 403);
        if (username.equals("security-test")) assertThat(admin.body()).contains("data-page=\"admin\"", "계정 권한 관리");
    }

    @Test void createOnlyOperatorCanOpenItsDomainWithoutReceivingReadAccess() throws Exception {
        var client = SecurityTestAccounts.login(port, false, "operator-create-test");
        assertThat(get(client, "/DeptSelectView").statusCode()).isEqualTo(200);
        onlyDeptLinks(get(client, "/").body());
        assertThat(get(client, "/api/dept/selectAll").statusCode()).isEqualTo(403);
    }

    @Test void emptyOperatorAndAnonymousCannotOpenProtectedDomainScreens() throws Exception {
        var operator = SecurityTestAccounts.login(port, false, "operator-empty-test");
        var home = get(operator, "/"); assertThat(home.statusCode()).isEqualTo(200);
        assertThat(home.body()).doesNotContain("href=\"/DeptSelectView\"", "href=\"/EmpSelectView\"", "href=\"/Emp2SelectView\"");
        var anonymous = HttpClient.newHttpClient();
        for (String path : new String[]{"/DeptSelectView", "/EmpSelectView", "/Emp2SelectView"}) {
            assertThat(get(operator, path).statusCode()).isEqualTo(403);
            assertThat(get(anonymous, path).statusCode()).isEqualTo(302);
        }
        assertThat(get(anonymous, "/api/auth/me").statusCode()).isEqualTo(401);
    }
}
