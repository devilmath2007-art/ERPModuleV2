package jin.boot.erp;

import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "erp.bootstrap.enabled=false")
@Import(SecurityTestAccounts.class)
class SecurityIntegrationTest {
    @LocalServerPort int port;
    @Test void publicSignupViewAndAnonymousCsrfWorkWithoutWritingAccounts() throws Exception {
        var client = HttpClient.newBuilder().cookieHandler(new java.net.CookieManager(null,java.net.CookiePolicy.ACCEPT_ALL)).build();
        var page = request(client,"/register","GET",null);
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body().contains("data-page=\"register\"") && page.body().contains("로그인 화면으로")).isTrue();
        var login = request(client,"/login?error","GET",null);
        for (String expected : new String[]{"/register", "/js/password-toggle.js", "aria-label=\"비밀번호 표시\"", "승인 대기"})
            assertThat(login.body().contains(expected)).as("로그인 안내 및 표시 버튼 존재").isTrue();
        var csrf = new tools.jackson.databind.ObjectMapper().readTree(request(client,"/api/csrf","GET",null).body());
        // 잘못된 비밀번호는 DB 준비/중복 검사/저장 전에 거부된다.
        var result = client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/auth/register"))
                .header("Content-Type","application/json").header(csrf.get("headerName").asText(),csrf.get("token").asText())
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"never-saved-test\",\"password\":\"\",\"confirmation\":\"\"}"))
                .build(),HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).isEqualTo(400);
    }
    HttpResponse<String> request(HttpClient client, String path, String method, String token) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) builder.header("X-CSRF-TOKEN", token);
        return client.send(builder.method(method, HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test void authenticationCsrfAndLogoutProtectExistingManagementWithoutDatabaseWrites() throws Exception {
        var anonymous = HttpClient.newHttpClient();
        for (String path : new String[]{"/", "/DeptSelectView", "/EmpSelectView", "/Emp2SelectView"})
            assertThat(request(anonymous, path, "GET", null).statusCode()).isEqualTo(302);
        assertThat(request(anonymous, "/api/dept/selectAll", "GET", null).statusCode()).isEqualTo(401);
        assertThat(request(anonymous, "/css/style.css", "GET", null).statusCode()).isEqualTo(200);
        var client = SecurityTestAccounts.login(port);
        assertThat(request(client, "/", "GET", null).statusCode()).isEqualTo(200);
        assertThat(request(client, "/api/dept/insert", "POST", null).statusCode()).isEqualTo(403);
        var csrf = new tools.jackson.databind.ObjectMapper().readTree(request(client, "/api/csrf", "GET", null).body());
        // 잘못된 입력: CSRF 필터 통과만 확인하고 업무 데이터 쓰기는 유발하지 않는다.
        assertThat(request(client, "/api/dept/insert", "POST", csrf.get("token").asText()).statusCode()).isEqualTo(400);
        assertThat(request(client, "/logout", "POST", csrf.get("token").asText()).statusCode()).isEqualTo(302);
        assertThat(request(client, "/api/dept/selectAll", "GET", null).statusCode()).isEqualTo(401);
    }

    void discardSession(HttpClient client) {
        var manager = (java.net.CookieManager) client.cookieHandler().orElseThrow();
        var store = manager.getCookieStore();
        for (var uri : store.getURIs()) {
            for (var cookie : store.get(uri)) {
                if (cookie.getName().equals("JSESSIONID")) store.remove(uri, cookie);
            }
        }
    }

    @Test void rememberMeRestoresAuthenticationWithoutSessionAndLogoutClearsIt() throws Exception {
        var client = SecurityTestAccounts.login(port, true);
        var manager = (java.net.CookieManager) client.cookieHandler().orElseThrow();
        var cookies = manager.getCookieStore().getCookies();
        assertThat(cookies.stream().anyMatch(c -> c.getName().equals("remember-me")
                && c.isHttpOnly() && c.getMaxAge() > 0 && c.getMaxAge() <= 14 * 24 * 60 * 60)).isTrue();
        discardSession(client);
        assertThat(request(client, "/", "GET", null).statusCode()).isEqualTo(200);
        var csrf = new tools.jackson.databind.ObjectMapper().readTree(request(client, "/api/csrf", "GET", null).body());
        assertThat(request(client, "/logout", "POST", csrf.get("token").asText()).statusCode()).isEqualTo(302);
        assertThat(manager.getCookieStore().getCookies().stream()
                .noneMatch(c -> c.getName().equals("remember-me"))).isTrue();
        discardSession(client);
        assertThat(request(client, "/", "GET", null).statusCode()).isEqualTo(302);
    }

    @Test void uncheckedRememberMeDoesNotPersistLoginAndLoginPageOffersIndependentOptions() throws Exception {
        var client = SecurityTestAccounts.login(port);
        var manager = (java.net.CookieManager) client.cookieHandler().orElseThrow();
        assertThat(manager.getCookieStore().getCookies().stream()
                .noneMatch(c -> c.getName().equals("remember-me"))).isTrue();
        discardSession(client);
        assertThat(request(client, "/", "GET", null).statusCode()).isEqualTo(302);
        var page = request(client, "/login", "GET", null);
        assertThat(page.statusCode()).isEqualTo(200);
        assertThat(page.body()).contains("아이디 기억하기", "로그인 상태 유지", "name=\"remember-me\"", "/js/login.js");
        assertThat(request(HttpClient.newHttpClient(), "/js/login.js", "GET", null).statusCode()).isEqualTo(200);
    }
}
