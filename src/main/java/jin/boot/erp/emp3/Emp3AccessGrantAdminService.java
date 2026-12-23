package jin.boot.erp.emp3;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import jin.boot.erp.repository.AccountRepository;
import jin.boot.erp.security.Emp3GrantAdminPolicy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly=true)
public class Emp3AccessGrantAdminService {
    private static final Map<String,String> CAPABILITY_LABELS=Map.ofEntries(
        Map.entry("HR_PROFILE_READ","인사·조직 조회"),Map.entry("HR_PROFILE_WRITE","인사·조직 입력"),
        Map.entry("COMPENSATION_READ","계약 보수 조회"),Map.entry("COMPENSATION_WRITE","계약 보수 입력"),
        Map.entry("LABOR_COST_READ","인건비 조회"),Map.entry("LABOR_COST_WRITE","인건비 입력"),
        Map.entry("APPRAISAL_READ","평가·성과 조회"),Map.entry("APPRAISAL_WRITE","평가·성과 작성·계산"),
        Map.entry("APPRAISAL_MODEL_WRITE","평가 지표·모델 작성"),Map.entry("APPRAISAL_MODEL_APPROVE","평가 모델 승인"),
        Map.entry("APPRAISAL_REVIEW","평가 검토·확정"),Map.entry("APPRAISAL_RELEASE","확정 평가 공개"),
        Map.entry("APPRAISAL_CONTRIBUTION_APPROVE","성과·기여 배분 승인"));
    private final JdbcTemplate db;private final AccountRepository accounts;private final Emp3GrantAdminPolicy admin;
    private final Emp3GrantAudit audit;private final ApplicationEventPublisher events;
    public record Grant(String id,String dataset,long accountId,String capability,String scope,String organization,LocalDate validFrom,LocalDate validTo){
        public boolean editable(){return CAPABILITY_LABELS.containsKey(capability)&&scope.equals("ORG");}
    }
    public record Create(String dataset,String capability,String scope,String organization,LocalDate validFrom,LocalDate validTo,String reason,String requestId,String revision){}
    public record Revoke(String dataset,String reason,String requestId,String revision){}
    public Emp3AccessGrantAdminService(JdbcTemplate db,AccountRepository accounts,Emp3GrantAdminPolicy admin,Emp3GrantAudit audit,ApplicationEventPublisher events){
        if(!audit.uses(db))throw new IllegalArgumentException("Grant and audit must share JdbcTemplate/DataSource");
        this.db=db;this.accounts=accounts;this.admin=admin;this.audit=audit;this.events=events;
    }
    public Map<String,Object> options(String dataset){
        var actor=admin.manager();
        var datasets=db.queryForList("SELECT DATASET_ID,NAME,KIND FROM E3_DATASET WHERE END_ON>START_ON ORDER BY DATASET_ID FETCH FIRST 201 ROWS ONLY");
        if(datasets.size()>200)throw bad("자료 묶음 목록 상한을 초과했습니다.");
        List<Map<String,Object>> organizations=List.of();
        if(dataset!=null&&!dataset.isBlank()){
            dataset(dataset);
            organizations=plain(db.queryForList("SELECT ID,NAME,VALID_FROM,VALID_TO FROM E3_ORG WHERE DATASET_ID=? ORDER BY ID FETCH FIRST 501 ROWS ONLY",dataset));
            if(organizations.size()>500)throw bad("조직 목록 상한을 초과했습니다.");
        }
        return Map.of("managerId",actor.id(),"datasets",datasets,"organizations",organizations,"capabilities",CAPABILITY_LABELS.keySet().stream().sorted().toList(),"capabilityLabels",CAPABILITY_LABELS,"scopes",List.of("ORG"));
    }
    public Map<String,Object> list(long target,String dataset){
        var actor=admin.manager();var who=admin.target(actor,target);dataset(dataset);
        return view(who.id(),dataset,rows(target,dataset));
    }
    @Transactional
    public Map<String,Object> create(long target,Create request){
        if(request==null)throw bad("권한 입력이 필요합니다.");
        var actor=lock(target);check(request.requestId(),request.revision(),request.reason());
        if(!CAPABILITY_LABELS.containsKey(request.capability())||!"ORG".equals(request.scope()))throw bad("허용되지 않은 EMP3 권한 또는 범위입니다.");
        dataset(request.dataset());Emp3Service.id(request.organization());period(request.validFrom(),request.validTo());
        var canonical=Arrays.asList("GRANT",target,request.dataset(),request.capability(),request.scope(),request.organization(),request.validFrom().toString(),date(request.validTo()),request.reason().strip());
        String hash=hash(canonical);var replay=replay(request.requestId(),hash,actor.id(),target,request.dataset());if(replay!=null)return replay;
        var current=rows(target,request.dataset());revision(current,request.revision());
        var org=db.queryForList("SELECT ID,VALID_FROM,VALID_TO FROM E3_ORG WHERE DATASET_ID=? AND ID=?",request.dataset(),request.organization());
        if(org.size()!=1||Emp3Integrity.date(org.getFirst().get("VALID_FROM")).isAfter(request.validFrom())||org.getFirst().get("VALID_TO")!=null&&(request.validTo()==null||Emp3Integrity.date(org.getFirst().get("VALID_TO")).isBefore(request.validTo())))throw bad("조직이 없거나 권한 기간 전체에 유효하지 않습니다.");
        if(current.stream().anyMatch(g->g.capability().equals(request.capability())&&g.scope().equals(request.scope())&&g.organization().equals(request.organization())&&g.validFrom().equals(request.validFrom())&&Objects.equals(g.validTo(),request.validTo())))throw conflict("동일한 권한이 이미 있습니다.");
        var grant=new Grant(UUID.randomUUID().toString(),request.dataset(),target,request.capability(),request.scope(),request.organization(),request.validFrom(),request.validTo());
        int added=db.update("INSERT INTO E3_ACCESS_GRANT (DATASET_ID,ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO) VALUES (?,?,?,?,?,?,?,?)",grant.dataset(),grant.id(),target,grant.capability(),grant.scope(),grant.organization(),java.sql.Date.valueOf(grant.validFrom()),grant.validTo()==null?null:java.sql.Date.valueOf(grant.validTo()));
        if(added!=1)throw new IllegalStateException("Grant insert incomplete");
        long auditId=audit.append(new Emp3GrantAudit.Change(request.requestId(),hash,actor.id(),target,"GRANT",null,grant,request.reason().strip()));
        events.publishEvent(new Emp3Events.GrantChanged(grant.dataset(),admin.target(actor,target).username()));
        return receipt(target,grant.dataset(),grant.id(),auditId,false);
    }
    @Transactional
    public Map<String,Object> revoke(long target,String grantId,Revoke request){
        if(request==null)throw bad("회수 입력이 필요합니다.");
        var actor=lock(target);check(request.requestId(),request.revision(),request.reason());dataset(request.dataset());Emp3Service.id(grantId);
        String hash=hash(List.of("REVOKE",target,request.dataset(),grantId,request.reason().strip()));
        var replay=replay(request.requestId(),hash,actor.id(),target,request.dataset());if(replay!=null)return replay;
        var current=rows(target,request.dataset());revision(current,request.revision());
        var grant=current.stream().filter(g->g.id().equals(grantId)).findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND,"권한을 찾을 수 없습니다."));
        if(!grant.editable())throw new org.springframework.security.access.AccessDeniedException("Grant is not editable in this stage");
        var end=grant.validTo()==null?null:java.sql.Date.valueOf(grant.validTo());
        int removed=db.update("DELETE FROM E3_ACCESS_GRANT WHERE DATASET_ID=? AND ID=? AND ACTOR_ACCOUNT_ID=? AND CAPABILITY=? AND SCOPE_KIND='ORG' AND ORG_ID=? AND VALID_FROM=? AND (VALID_TO=? OR (VALID_TO IS NULL AND ? IS NULL))",request.dataset(),grantId,target,grant.capability(),grant.organization(),java.sql.Date.valueOf(grant.validFrom()),end,end);
        if(removed!=1)throw conflict("권한이 변경되었습니다. 다시 조회하세요.");
        long auditId=audit.append(new Emp3GrantAudit.Change(request.requestId(),hash,actor.id(),target,"REVOKE",grant,null,request.reason().strip()));
        events.publishEvent(new Emp3Events.GrantChanged(grant.dataset(),admin.target(actor,target).username()));
        return receipt(target,grant.dataset(),grant.id(),auditId,false);
    }
    /** Atomic mixed grant/revoke/period-edit request. Existing single-item APIs remain available. */
    public record BatchItem(String action,String grantId,String capability,String organization,LocalDate validFrom,LocalDate validTo){}
    public record Batch(String dataset,List<BatchItem> changes,String reason,String requestId,String revision){}
    @Transactional
    public Map<String,Object> batch(long target,Batch request){
        if(request==null)throw bad("일괄 권한 입력이 필요합니다.");
        var actor=lock(target);
        check(request.requestId(),request.revision(),request.reason());
        dataset(request.dataset());
        if(request.changes()==null||request.changes().isEmpty()||request.changes().size()>100)
            throw bad("변경할 권한은 1~100건이어야 합니다.");
        var current=rows(target,request.dataset());
        var byId=new HashMap<String,Grant>();
        current.forEach(g->byId.put(g.id(),g));
        var additions=new ArrayList<Grant>();
        var removals=new ArrayList<Grant>();
        var seenIds=new HashSet<String>();
        var planned=new ArrayList<Grant>(current);
        String reason=request.reason().strip();
        String fingerprint=hash(Arrays.asList("BATCH",target,request.dataset(),request.changes(),reason));
        // Each audit row uses a deterministic distinct UUID because the audit key is unique.
        var keys=new ArrayList<String>();
        for(int i=0;i<request.changes().size()*2;i++)
            keys.add(UUID.nameUUIDFromBytes((request.requestId()+":"+i).getBytes(StandardCharsets.UTF_8)).toString());
        var previous=new ArrayList<Map<String,Object>>();
        for(String key:keys)previous.addAll(audit.previous(key));
        if(!previous.isEmpty()){
            // A completed batch writes one audit row for every physical insert/delete.
            // A partial or inconsistent audit set must never be accepted as a successful replay.
            int expected=0;
            for(BatchItem item:request.changes()){
                if(item==null||item.action()==null||!List.of("GRANT","REVOKE","EDIT_PERIOD").contains(item.action()))
                    throw bad("변경 작업이 올바르지 않습니다.");
                expected+="EDIT_PERIOD".equals(item.action())?2:1;
            }
            if(previous.size()!=expected||previous.stream().anyMatch(row->!fingerprint.equals(row.get("REQUEST_HASH"))
                    ||((Number)row.get("ACTOR_ACCOUNT_ID")).longValue()!=actor.id()
                    ||((Number)row.get("TARGET_ACCOUNT_ID")).longValue()!=target))
                throw conflict("요청 감사 기록이 불완전하거나 다른 변경에 사용되었습니다.");
            return batchReceipt(target,request.dataset(),true);
        }
        revision(current,request.revision());
        for(BatchItem item:request.changes()){
            if(item==null||item.action()==null)throw bad("변경 작업이 올바르지 않습니다.");
            String action=item.action();
            if(!List.of("GRANT","REVOKE","EDIT_PERIOD").contains(action))throw bad("지원하지 않는 변경 작업입니다.");
            if("GRANT".equals(action)){
                if(!CAPABILITY_LABELS.containsKey(item.capability()))throw bad("허용되지 않은 권한입니다.");
                Emp3Service.id(item.organization());period(item.validFrom(),item.validTo());
                checkOrganization(request.dataset(),item.organization(),item.validFrom(),item.validTo());
                var grant=new Grant(UUID.randomUUID().toString(),request.dataset(),target,item.capability(),"ORG",item.organization(),item.validFrom(),item.validTo());
                additions.add(grant);planned.add(grant);
            }else{
                Emp3Service.id(item.grantId());
                if(!seenIds.add(item.grantId()))throw bad("동일한 기존 권한을 여러 번 변경할 수 없습니다.");
                Grant old=byId.get(item.grantId());
                if(old==null)throw new ResponseStatusException(NOT_FOUND,"기존 권한을 찾을 수 없습니다.");
                if(!old.editable())throw new org.springframework.security.access.AccessDeniedException("ORG 권한만 변경할 수 있습니다.");
                removals.add(old);planned.remove(old);
                if("EDIT_PERIOD".equals(action)){
                    period(item.validFrom(),item.validTo());
                    checkOrganization(request.dataset(),old.organization(),item.validFrom(),item.validTo());
                    var replacement=new Grant(old.id(),old.dataset(),old.accountId(),old.capability(),old.scope(),old.organization(),item.validFrom(),item.validTo());
                    additions.add(replacement);planned.add(replacement);
                }
            }
        }
        var signatures=new HashSet<String>();
        for(Grant g:planned){
            if(!g.editable())continue;
            String sig=hash(Arrays.asList(g.capability(),g.scope(),g.organization(),g.validFrom(),date(g.validTo())));
            if(!signatures.add(sig))throw conflict("동일한 권한과 기간이 중복됩니다.");
        }
        // Deletions precede additions so a period edit retains the original grant ID.
        int index=0;long lastAudit=0;
        for(Grant old:removals){
            var end=old.validTo()==null?null:java.sql.Date.valueOf(old.validTo());
            int n=db.update("DELETE FROM E3_ACCESS_GRANT WHERE DATASET_ID=? AND ID=? AND ACTOR_ACCOUNT_ID=? AND CAPABILITY=? AND SCOPE_KIND='ORG' AND ORG_ID=? AND VALID_FROM=? AND (VALID_TO=? OR (VALID_TO IS NULL AND ? IS NULL))",
                old.dataset(),old.id(),target,old.capability(),old.organization(),java.sql.Date.valueOf(old.validFrom()),end,end);
            if(n!=1)throw conflict("권한이 변경되었습니다. 다시 조회하세요.");
            lastAudit=audit.append(new Emp3GrantAudit.Change(keys.get(index++),fingerprint,actor.id(),target,"REVOKE",old,null,reason));
        }
        for(Grant grant:additions){
            int n=db.update("INSERT INTO E3_ACCESS_GRANT (DATASET_ID,ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO) VALUES (?,?,?,?,?,?,?,?)",
                grant.dataset(),grant.id(),target,grant.capability(),grant.scope(),grant.organization(),
                java.sql.Date.valueOf(grant.validFrom()),grant.validTo()==null?null:java.sql.Date.valueOf(grant.validTo()));
            if(n!=1)throw new IllegalStateException("Grant insert incomplete");
            lastAudit=audit.append(new Emp3GrantAudit.Change(keys.get(index++),fingerprint,actor.id(),target,"GRANT",null,grant,reason));
        }
        events.publishEvent(new Emp3Events.GrantChanged(request.dataset(),admin.target(actor,target).username()));
        var result=new LinkedHashMap<>(batchReceipt(target,request.dataset(),false));
        result.put("auditId",Long.toString(lastAudit));
        return result;
    }
    private Map<String,Object> batchReceipt(long target,String dataset,boolean replayed){
        var result=new LinkedHashMap<>(view(target,dataset,rows(target,dataset)));
        result.put("replayed",replayed);
        return result;
    }
    private void checkOrganization(String dataset,String orgId,LocalDate from,LocalDate to){
        var org=db.queryForList("SELECT ID,VALID_FROM,VALID_TO FROM E3_ORG WHERE DATASET_ID=? AND ID=?",dataset,orgId);
        if(org.size()!=1||Emp3Integrity.date(org.getFirst().get("VALID_FROM")).isAfter(from)
            ||org.getFirst().get("VALID_TO")!=null&&(to==null||Emp3Integrity.date(org.getFirst().get("VALID_TO")).isBefore(to)))
            throw bad("조직이 없거나 권한 기간 전체에 유효하지 않습니다.");
    }
    private Emp3GrantAdminPolicy.Actor lock(long target){
        if(!TransactionSynchronizationManager.isActualTransactionActive())throw new IllegalStateException("Grant mutation requires transaction");
        if(target<=0)throw bad("대상 계정이 올바르지 않습니다.");
        var initial=admin.manager();admin.target(initial,target);
        for(long id:new TreeSet<>(List.of(initial.id(),target)))accounts.findForPermissionUpdate(id).orElseThrow(()->conflict("계정 상태가 변경되었습니다."));
        var current=admin.manager();if(current.id()!=initial.id())throw conflict("관리자 상태가 변경되었습니다.");admin.target(current,target);return current;
    }
    private void dataset(String dataset){
        Emp3Service.id(dataset);if(dataset.length()>32)throw bad("자료 묶음 식별자가 올바르지 않습니다.");
        if(db.queryForList("SELECT DATASET_ID FROM E3_DATASET WHERE DATASET_ID=? AND END_ON>START_ON",dataset).size()!=1)throw bad("유효한 자료 묶음이 아닙니다.");
    }
    private void period(LocalDate start,LocalDate end){
        if(start==null||start.getYear()<1||start.getYear()>9989)throw bad("시작일을 확인하세요.");
        if(end!=null){if(end.getYear()>9999)throw bad("종료일을 확인하세요.");Emp3Service.window(start,end);}
    }
    private void check(String requestId,String revision,String reason){
        try{if(requestId==null||!UUID.fromString(requestId).toString().equals(requestId))throw new IllegalArgumentException();}catch(IllegalArgumentException e){throw bad("요청 ID가 올바르지 않습니다.");}
        if(revision==null||!revision.matches("[a-f0-9]{64}"))throw bad("권한 목록 revision이 필요합니다.");
        if(reason==null||reason.strip().isEmpty()||reason.length()>200||reason.matches("(?is).*(?:password|passwd|bearer|token|secret|api[_ -]?key|비밀번호|토큰|[\\p{Cntrl}]|[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}|01[016789][- ]?\\d{3,4}[- ]?\\d{4}|\\d{6}-[1-4]\\d{6}|gh[pousr]_|sk-).*"))throw bad("변경 사유는 비밀정보 없이 1~200자로 입력하세요.");
    }
    private List<Grant> rows(long target,String dataset){
        var result=db.queryForList("SELECT ID,DATASET_ID,ACTOR_ACCOUNT_ID,CAPABILITY,SCOPE_KIND,ORG_ID,VALID_FROM,VALID_TO FROM E3_ACCESS_GRANT WHERE ACTOR_ACCOUNT_ID=? AND DATASET_ID=? ORDER BY ID FETCH FIRST 1001 ROWS ONLY",target,dataset);
        if(result.size()>1000)throw bad("권한 목록 상한을 초과했습니다.");
        return result.stream().map(r->new Grant(r.get("ID").toString(),r.get("DATASET_ID").toString(),((Number)r.get("ACTOR_ACCOUNT_ID")).longValue(),r.get("CAPABILITY").toString(),r.get("SCOPE_KIND").toString(),(String)r.get("ORG_ID"),Emp3Integrity.date(r.get("VALID_FROM")),r.get("VALID_TO")==null?null:Emp3Integrity.date(r.get("VALID_TO")))).toList();
    }
    private Map<String,Object> view(long target,String dataset,List<Grant> rows){return Map.of("accountId",target,"dataset",dataset,"grants",rows,"revision",hash(rows));}
    private void revision(List<Grant> rows,String expected){if(!hash(rows).equals(expected))throw conflict("권한 목록이 변경되었습니다. 다시 조회한 뒤 확인하세요.");}
    private Map<String,Object> replay(String key,String hash,long actor,long target,String dataset){
        var old=audit.previous(key);if(old.isEmpty())return null;
        var row=old.getFirst();if(old.size()!=1||((Number)row.get("ACTOR_ACCOUNT_ID")).longValue()!=actor||((Number)row.get("TARGET_ACCOUNT_ID")).longValue()!=target||!hash.equals(row.get("REQUEST_HASH")))throw conflict("요청 ID가 다른 변경에 사용되었습니다.");
        return receipt(target,dataset,row.get("GRANT_ID").toString(),((Number)row.get("AUDIT_ID")).longValue(),true);
    }
    private Map<String,Object> receipt(long target,String dataset,String grant,long audit,boolean replay){var out=new LinkedHashMap<>(view(target,dataset,rows(target,dataset)));out.put("grantId",grant);out.put("auditId",Long.toString(audit));out.put("replayed",replay);return out;}
    private static String date(LocalDate d){return d==null?"":d.toString();}
    private static String hash(Object value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(new tools.jackson.databind.ObjectMapper().writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
    private List<Map<String,Object>> plain(List<Map<String,Object>> rows){return rows.stream().map(r->{var out=new LinkedHashMap<>(r);for(String key:List.of("VALID_FROM","VALID_TO"))if(out.get(key)!=null)out.put(key,Emp3Integrity.date(out.get(key)).toString());return (Map<String,Object>)out;}).toList();}
    private ResponseStatusException bad(String text){return new ResponseStatusException(BAD_REQUEST,text);}
    private ResponseStatusException conflict(String text){return new ResponseStatusException(CONFLICT,text);}
}
