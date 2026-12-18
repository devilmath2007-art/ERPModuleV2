package jin.boot.erp.security;

import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.repository.AccountPermissionRepository;
import java.util.ArrayList;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {
    private final AccountRepository accounts;
    private final AccountPermissionRepository permissions;
    private final UserReadPolicyStore readPolicy;

    public CustomUserDetailsService(AccountRepository accounts, AccountPermissionRepository permissions) {
        this(accounts, permissions, null);
    }
    @org.springframework.beans.factory.annotation.Autowired
    public CustomUserDetailsService(AccountRepository accounts, AccountPermissionRepository permissions, UserReadPolicyStore readPolicy) {
        this.accounts = accounts;
        this.permissions = permissions;
        this.readPolicy = readPolicy;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var account = accounts.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("계정을 찾을 수 없습니다."));
        var authorities = new ArrayList<String>();
        authorities.add("ROLE_" + account.getRole());
        if ("OPERATOR".equals(account.getRole())) {
            permissions.findPermissionCodesByAccountId(account.getId()).stream()
                    // 마스터의 Permission 코드가 ROLE authority로 해석되지 않도록 분리한다.
                    .filter(code -> !code.startsWith("ROLE_"))
                    .forEach(authorities::add);
        } else if ("DEVELOPER".equals(account.getRole())) {
            permissions.findPermissionCodesByAccountId(account.getId()).stream()
                    .filter(ChatbotUsePolicy.CODE::equals).forEach(authorities::add);
        } else if ("USER".equals(account.getRole())) {
            if (readPolicy != null && readPolicy.isManaged(account.getId())) {
                permissions.findPermissionCodesByAccountId(account.getId()).stream()
                        .filter(UserReadPolicyStore.READ_CODES::contains).forEach(authorities::add);
            } else authorities.addAll(UserReadPolicyStore.READ_CODES);
        }
        return User.withUsername(account.getUsername())
                .password(account.getPassword())
                .authorities(authorities.toArray(String[]::new))
                .disabled(!account.isEnabled())
                .build();
    }
}
