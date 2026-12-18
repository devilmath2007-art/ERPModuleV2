package jin.boot.erp.security;

import jin.boot.erp.entity.Account;
import jin.boot.erp.entity.AccountPermission;
import jin.boot.erp.entity.Permission;
import jin.boot.erp.repository.AccountPermissionRepository;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.repository.PermissionRepository;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AccountPermissionAdminService {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;

    public record AccountSummary(Long id, String username, String role, boolean enabled, long permissionCount) {}
    public record PermissionView(Long id, String code, String name) {}
    public record AccountGrants(AccountSummary account, List<PermissionView> permissions) {}
    private final AccountRepository accounts;
    private final PermissionRepository permissions;
    private final AccountPermissionRepository assignments;
    private final ApplicationEventPublisher events;
    public AccountPermissionAdminService(AccountRepository accounts, PermissionRepository permissions,
            AccountPermissionRepository assignments, ApplicationEventPublisher events) {
        this.accounts = accounts; this.permissions = permissions; this.assignments = assignments; this.events = events;
    }
    public List<AccountSummary> accounts() {
        var counts = assignments.countByAccount().stream().collect(Collectors.toMap(
                AccountPermissionRepository.PermissionCount::getAccountId,
                AccountPermissionRepository.PermissionCount::getPermissionCount));
        return accounts.findAll(Sort.by("username")).stream()
                .map(a -> summary(a, counts.getOrDefault(a.getId(), 0L))).toList();
    }
    public List<PermissionView> permissions() {
        return permissions.findAll(Sort.by("permissionCode")).stream().map(this::view).toList();
    }
    public AccountGrants grants(Long id) {
        var account = accounts.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "계정을 찾을 수 없습니다."));
        return grants(account, assignments.findAssignments(id));
    }
    @Transactional
    public AccountGrants replace(Long id, List<Long> selectedIds) {
        if (selectedIds == null || selectedIds.size() > 12
                || selectedIds.stream().anyMatch(value -> value == null || value <= 0)
                || new HashSet<>(selectedIds).size() != selectedIds.size()) {
            throw error(HttpStatus.BAD_REQUEST, "중복 없는 올바른 Permission ID 목록이 필요합니다.");
        }
        var account = accounts.findForPermissionUpdate(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "계정을 찾을 수 없습니다."));
        if (!"OPERATOR".equals(account.getRole())) {
            throw error(HttpStatus.FORBIDDEN, "OPERATOR 계정만 권한을 변경할 수 있습니다.");
        }
        var selected = permissions.findAllById(selectedIds);
        if (selected.size() != selectedIds.size() || selected.stream().anyMatch(p ->
                !p.getPermissionCode().matches("(DEPT|EMP|EMP2)_(READ|CREATE|UPDATE|DELETE)"))) {
            throw error(HttpStatus.BAD_REQUEST, "존재하지 않거나 허용되지 않은 Permission입니다.");
        }
        var current = assignments.findAssignments(id);
        var wanted = new HashSet<>(selectedIds);
        var existing = current.stream().map(ap -> ap.getPermission().getPermissionId()).collect(Collectors.toSet());
        var revoked = current.stream().filter(ap -> ap.getPermission().getPermissionCode().matches("(DEPT|EMP|EMP2)_(READ|CREATE|UPDATE|DELETE)"))
                .filter(ap -> !wanted.contains(ap.getPermission().getPermissionId())).toList();
        var added = selected.stream().filter(p -> !existing.contains(p.getPermissionId()))
                .map(p -> new AccountPermission(account, p)).toList();
        assignments.deleteAll(revoked);
        assignments.saveAll(added);
        assignments.flush(); // 실패 시 트랜잭션 전체 롤백. 알림은 COMMIT 이후에만 전달한다.
        if (!revoked.isEmpty() || !added.isEmpty()) {
            events.publishEvent(new PermissionEvents.Changed(account.getUsername()));
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.PERMISSIONS, id);
        }
        return grants(account, assignments.findAssignments(id));
    }
    private AccountGrants grants(Account account, List<AccountPermission> rows) {
        return new AccountGrants(summary(account, rows.size()), rows.stream()
                .filter(ap -> ap.getPermission().getPermissionCode().matches("(DEPT|EMP|EMP2)_(READ|CREATE|UPDATE|DELETE)"))
                .map(ap -> view(ap.getPermission()))
                .sorted(Comparator.comparing(PermissionView::code)).toList());
    }
    private AccountSummary summary(Account a, long count) {
        return new AccountSummary(a.getId(), a.getUsername(), a.getRole(), a.isEnabled(), count);
    }
    private PermissionView view(Permission p) { return new PermissionView(p.getPermissionId(), p.getPermissionCode(), p.getPermissionName()); }
    private ResponseStatusException error(HttpStatus status, String message) { return new ResponseStatusException(status, message); }
}
