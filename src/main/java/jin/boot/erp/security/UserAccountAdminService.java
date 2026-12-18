package jin.boot.erp.security;

import jin.boot.erp.entity.*;
import jin.boot.erp.repository.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class UserAccountAdminService {
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private jin.boot.erp.audit.AuditTrail audit;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatbotPermissionAudit chatbotAudit;
    @org.springframework.beans.factory.annotation.Autowired(required=false) private ChatbotUsePolicy chatbotPolicy;

    public record UserPolicy(Long id, String username, String role, boolean enabled, boolean managed,
            List<AccountPermissionAdminService.PermissionView> permissions) {}
    private final AccountRepository accounts;
    private final AccountPermissionRepository assignments;
    private final PermissionRepository permissions;
    private final UserReadPolicyStore policy;
    private final ApplicationEventPublisher events;
    public UserAccountAdminService(AccountRepository accounts, AccountPermissionRepository assignments,
            PermissionRepository permissions, UserReadPolicyStore policy, ApplicationEventPublisher events) {
        this.accounts=accounts;this.assignments=assignments;this.permissions=permissions;this.policy=policy;this.events=events;
    }
    public UserPolicy read(Long id) {
        var account=accounts.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND,"계정이 없습니다."));
        requireUser(account,false);
        return view(account,"USER",policy.isManaged(id),effectiveReads(account));
    }
    @Transactional
    public UserPolicy replaceReads(Long id, List<Long> ids) {
        if(ids==null || ids.size()>3 || ids.stream().anyMatch(v -> v==null || v<=0) || new HashSet<>(ids).size()!=ids.size())
            throw new ResponseStatusException(BAD_REQUEST,"중복 없는 READ Permission ID 목록이 필요합니다.");
        policy.requireReady();
        var account=lock(id);requireUser(account,true);
        var selected=permissions.findAllById(ids);
        if(selected.size()!=ids.size() || selected.stream().anyMatch(p -> !UserReadPolicyStore.READ_CODES.contains(p.getPermissionCode())))
            throw new ResponseStatusException(BAD_REQUEST,"USER에는 세 가지 READ 권한만 설정할 수 있습니다.");
        var current=assignments.findAssignments(id);
        var existing=current.stream().map(a -> a.getPermission().getPermissionId()).collect(Collectors.toSet());
        assignments.deleteAll(current.stream().filter(a -> UserReadPolicyStore.READ_CODES.contains(a.getPermission().getPermissionCode()) && !ids.contains(a.getPermission().getPermissionId())).toList());
        assignments.saveAll(selected.stream().filter(p -> !existing.contains(p.getPermissionId())).map(p -> new AccountPermission(account,p)).toList());
        boolean auditChanged = audit != null && (!policy.isManaged(id) || !new HashSet<>(ids).equals(current.stream().filter(a -> UserReadPolicyStore.READ_CODES.contains(a.getPermission().getPermissionCode())).map(a -> a.getPermission().getPermissionId()).collect(Collectors.toSet())));
        assignments.flush();policy.manage(id);
        if (auditChanged) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.USER_READS, id);
        events.publishEvent(new PermissionEvents.Changed(account.getUsername()));
        return view(account,"USER",true,selected);
    }
    @Transactional
    public UserPolicy promote(Long id) {
        var account=lock(id);requireUser(account,true);
        var reads=effectiveReads(account);
        // USER에서 효력이 없던 쓰기 행이 있어도 승급으로 활성화되지 않도록 READ만 유지한다.
        var current = assignments.findAssignments(id);
        auditChatbotRemoval(account,current);
        assignments.deleteAll(current);assignments.flush();
        assignments.saveAll(reads.stream().map(p -> new AccountPermission(account,p)).toList());assignments.flush();
        policy.promote(id);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.PROMOTE, id);
        events.publishEvent(new PermissionEvents.Changed(account.getUsername()));
        return view(account,"OPERATOR",true,reads);
    }
    @Transactional
    public UserPolicy demote(Long id) {
        var account=lock(id);
        if (!"OPERATOR".equals(account.getRole()))
            throw new ResponseStatusException(FORBIDDEN,"OPERATOR 계정만 USER로 강등할 수 있습니다.");
        policy.requireReady();
        var current=assignments.findAssignments(id);
        auditChatbotRemoval(account,current);
        var reads=current.stream().map(AccountPermission::getPermission)
                .filter(p -> UserReadPolicyStore.READ_CODES.contains(p.getPermissionCode())).toList();
        // READ 연결 행은 그대로 보존하고 쓰기 및 그 밖의 업무 authority 행만 회수한다.
        assignments.deleteAll(current.stream().filter(ap -> !UserReadPolicyStore.READ_CODES.contains(ap.getPermission().getPermissionCode())).toList());
        assignments.flush();
        policy.demote(id);
        if (audit != null) audit.success(jin.boot.erp.audit.AuditEntry.Domain.ACCOUNT, jin.boot.erp.audit.AuditEntry.Action.DEMOTE, id);
        events.publishEvent(new PermissionEvents.Changed(account.getUsername()));
        return view(account,"USER",true,reads);
    }
    private void auditChatbotRemoval(Account account,List<AccountPermission> current) {
        var chatbot=current.stream().filter(a -> ChatbotUsePolicy.CODE.equals(a.getPermission().getPermissionCode())).toList();
        if(chatbot.isEmpty())return;
        if(chatbotAudit==null || chatbotPolicy==null)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"챗봇 권한 감사가 필요합니다.");
        var actor=chatbotPolicy.manager();
        for(var row:chatbot) chatbotAudit.append(actor.id(),account.getId(),false,row.getId(),null,
                UUID.randomUUID().toString(),ChatbotUsePolicy.hash(List.of("ROLE_CHATBOT_REMOVAL",account.getId(),account.getRole())));
        events.publishEvent(new ChatbotUseEvents.Changed(account.getUsername()));
    }
    private List<Permission> effectiveReads(Account account) {
        if(policy.isManaged(account.getId())) return assignments.findAssignments(account.getId()).stream()
                .map(AccountPermission::getPermission).filter(p -> UserReadPolicyStore.READ_CODES.contains(p.getPermissionCode())).toList();
        var reads=permissions.findAll().stream().filter(p -> UserReadPolicyStore.READ_CODES.contains(p.getPermissionCode())).toList();
        if(reads.size()!=3) throw new ResponseStatusException(CONFLICT,"기본 READ 권한 마스터를 확인하세요.");
        return reads;
    }
    private Account lock(Long id) { return accounts.findForPermissionUpdate(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND,"계정이 없습니다.")); }
    private void requireUser(Account account, boolean active) {
        if(!account.getRole().equals("USER")) throw new ResponseStatusException(FORBIDDEN,"USER 계정만 대상입니다.");
        if(active && !account.isEnabled()) throw new ResponseStatusException(CONFLICT,"승인된 활성 USER만 변경할 수 있습니다.");
    }
    private UserPolicy view(Account a,String role,boolean managed,List<Permission> rows) {
        return new UserPolicy(a.getId(),a.getUsername(),role,a.isEnabled(),managed,rows.stream().map(p ->
                new AccountPermissionAdminService.PermissionView(p.getPermissionId(),p.getPermissionCode(),p.getPermissionName()))
                .sorted(Comparator.comparing(AccountPermissionAdminService.PermissionView::code)).toList());
    }
}
