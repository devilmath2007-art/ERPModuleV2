package jin.boot.erp.security;

import jin.boot.erp.entity.Account;
import jin.boot.erp.repository.AccountRepository;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class RegistrationService {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;

    public record AccountStatus(Long id, String username, String role, boolean enabled, boolean pending) {}
    public static class InvalidRegistration extends RuntimeException {
        private final Map<String, String> errors;
        InvalidRegistration(Map<String, String> errors) { super("회원가입 입력값을 확인하세요."); this.errors = errors; }
        public Map<String, String> errors() { return errors; }
    }
    private final AccountRepository accounts;
    private final RegistrationPendingStore pending;
    private final PasswordEncoder encoder;
    private final org.springframework.context.ApplicationEventPublisher events;
    public RegistrationService(AccountRepository accounts, RegistrationPendingStore pending, PasswordEncoder encoder) {
        this(accounts,pending,encoder,event -> {});
    }
    @org.springframework.beans.factory.annotation.Autowired
    public RegistrationService(AccountRepository accounts, RegistrationPendingStore pending, PasswordEncoder encoder,
            org.springframework.context.ApplicationEventPublisher events) {
        this.accounts = accounts; this.pending = pending; this.encoder = encoder;
        this.events = events;
    }
    public boolean available(String username) {
        if (!RegistrationPolicy.validUsername(username)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "아이디 형식을 확인하세요.");
        return accounts.findByUsername(username).isEmpty();
    }
    @Transactional
    public AccountStatus register(String username, String password, String confirmation) {
        var errors = RegistrationPolicy.validate(username, password, confirmation);
        if (!errors.isEmpty()) throw new InvalidRegistration(errors);
        pending.requireReady();
        if (accounts.findByUsername(username).isPresent()) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다.");
        var account = new Account();
        account.setUsername(username); account.setPassword(encoder.encode(password));
        account.setRole("USER"); account.setEnabled(false);
        account = accounts.saveAndFlush(account); // UNIQUE 제약으로 동시 중복 가입도 차단한다.
        pending.markNew(account.getId()); // 같은 JPA/JDBC 트랜잭션에서 처리한다.
        events.publishEvent(new PermissionEvents.ApprovalChanged());
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.REGISTER, account.getId());
        return status(account, false, true);
    }
    public List<AccountStatus> pendingAccounts() {
        pending.requireReady();
        return accounts.findAllById(pending.pendingIds()).stream()
                .filter(a -> a.getRole().equals("USER") && !a.isEnabled()).map(a -> status(a, false, true))
                .sorted(java.util.Comparator.comparing(AccountStatus::username)).toList();
    }
    @Transactional
    public AccountStatus approve(Long id) {
        pending.requireReady();
        var account = accounts.findForPermissionUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "계정을 찾을 수 없습니다."));
        if (!"USER".equals(account.getRole())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "신규 USER 계정만 승인할 수 있습니다.");
        if (account.isEnabled()) return status(account, true, false); // 중복 승인은 쓰기 없는 성공 응답.
        if (!pending.isPending(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "신규 승인 대기 계정이 아닙니다.");
        pending.approve(id); // ENABLED와 승인 표시만 변경한다. 비밀번호/ROLE/Permission은 건드리지 않는다.
        events.publishEvent(new PermissionEvents.ApprovalChanged());
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.APPROVE, account.getId());
        return status(account, true, false);
    }
    private AccountStatus status(Account a, boolean enabled, boolean waiting) { return new AccountStatus(a.getId(), a.getUsername(), a.getRole(), enabled, waiting); }
}
