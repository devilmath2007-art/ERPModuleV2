package jin.boot.erp.security;

import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 일회성 초기화. 사용 후 환경변수를 제거하면 실행되지 않는다. */
@Component
@ConditionalOnProperty(name = "erp.bootstrap.enabled", havingValue = "true")
public class DeveloperAccountInitializer implements ApplicationRunner {
    private final AccountRepository accounts;
    private final PasswordEncoder encoder;
    private final String username;
    private final String password;

    public DeveloperAccountInitializer(AccountRepository accounts, PasswordEncoder encoder,
            @Value("${ERP_BOOTSTRAP_USERNAME:}") String username,
            @Value("${ERP_BOOTSTRAP_PASSWORD:}") String password) {
        this.accounts = accounts;
        this.encoder = encoder;
        this.username = username;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (accounts.count() != 0) return;
        if (username.isBlank() || username.length() > 50 || password.isBlank()
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException("초기 계정 환경변수를 확인하세요. 아이디 1~50자, 비밀번호 UTF-8 1~72바이트가 필요합니다.");
        }
        var account = new Account();
        account.setUsername(username);
        account.setPassword(encoder.encode(password));
        account.setRole("DEVELOPER");
        account.setEnabled(true);
        accounts.save(account);
    }
}
