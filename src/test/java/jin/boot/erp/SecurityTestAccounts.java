package jin.boot.erp;

import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.repository.AccountPermissionRepository;
import jin.boot.erp.security.CustomUserDetailsService;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Oracle 계정을 생성하지 않고 실제 폼 로그인과 세션을 검증한다. */
@TestConfiguration
public class SecurityTestAccounts {
    static final String PASSWORD = UUID.randomUUID().toString();
    @Bean @Primary
    UserDetailsService testAccounts() {
        var repository = mock(AccountRepository.class);
        var permissions = mock(AccountPermissionRepository.class);
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        String[][] accounts = {{"security-test","DEVELOPER","11"},{"operator-read-test","OPERATOR","12"},
                {"operator-create-test","OPERATOR","13"},{"user-read-test","USER","14"},{"operator-empty-test","OPERATOR","15"}};
        for (String[] value : accounts) {
            var account = new Account();
            account.setId(Long.valueOf(value[2])); account.setUsername(value[0]); account.setPassword(hash);
            account.setRole(value[1]); account.setEnabled(true);
            when(repository.findByUsername(value[0])).thenReturn(Optional.of(account));
        }
        when(permissions.findPermissionCodesByAccountId(12L)).thenReturn(java.util.List.of("DEPT_READ"));
        when(permissions.findPermissionCodesByAccountId(13L)).thenReturn(java.util.List.of("DEPT_CREATE"));
        return new CustomUserDetailsService(repository, permissions);
    }

    static HttpClient login(int port) throws Exception {
        return login(port, false);
    }

    static HttpClient login(int port, boolean rememberMe) throws Exception {
        return login(port, rememberMe, "security-test");
    }

    static HttpClient login(int port, boolean rememberMe, String username) throws Exception {
        var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String base = "http://localhost:" + port;
        var page = client.send(HttpRequest.newBuilder(URI.create(base + "/login")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(page.statusCode()).as("Generated login page status").isEqualTo(200);
        var token = java.util.regex.Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(page.body());
        assertThat(token.find()).isTrue();
        var response = client.send(HttpRequest.newBuilder(URI.create(base + "/login"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=" + URLEncoder.encode(username, StandardCharsets.UTF_8) + "&password=" + PASSWORD
                        + (rememberMe ? "&remember-me=true" : "")
                        + "&_csrf=" + URLEncoder.encode(token.group(1), StandardCharsets.UTF_8))).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("location").orElse("")).endsWith("/");
        return client;
    }
}
