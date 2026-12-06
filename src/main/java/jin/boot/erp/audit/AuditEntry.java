package jin.boot.erp.audit;

import java.time.OffsetDateTime;
import java.util.UUID;

/** No free-form request, exception, identity or business payload is accepted. */
public record AuditEntry(String eventId, OffsetDateTime occurredAt, Long actorId, Domain domain,
        Action action, Long targetId, Result result, Reason reason, String requestId, Long count) {
    public enum Domain { AUTH, ACCOUNT, DEPT, EMP, EMP2, SECURITY, EMP3 }
    public enum Action { LOGIN, LOGOUT, REGISTER, APPROVE, PERMISSIONS, USER_READS, PROMOTE, DEMOTE, CREATE, UPDATE, DELETE, CSV_IMPORT, ACCESS, READ }
    public enum Result { SUCCESS, FAILURE, DENIED }
    public enum Reason { NONE, AUTHENTICATION, AUTHORIZATION, VALIDATION, CONFLICT, DATABASE, CSV_INVALID }
    public AuditEntry {
        UUID.fromString(eventId); UUID.fromString(requestId);
        java.util.Objects.requireNonNull(occurredAt); java.util.Objects.requireNonNull(domain);
        java.util.Objects.requireNonNull(action); java.util.Objects.requireNonNull(result); java.util.Objects.requireNonNull(reason);
        if(count!=null && count<0)throw new IllegalArgumentException("Invalid audit count");
    }
}
