
package jin.boot.erp.emp3;

import java.time.LocalDate;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * EMP3 access policy.
 * DEVELOPER: all organizations for read capabilities.
 * Other access: current and requested-period grants.
 */
@Service
public class Emp3Policy {

    private final JdbcTemplate db;

    public Emp3Policy(JdbcTemplate db) {
        this.db = db;
    }

    public record Scope(
            long actor,
            String employee,
            Set<String> organizations,
            boolean self,
            boolean assigned
    ) {}

    public Scope require(
            String dataset,
            String capability,
            LocalDate start,
            LocalDate end
    ) {
        var auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null
                || !auth.isAuthenticated()
                || auth.getName().equals("anonymousUser")) {
            throw new AccessDeniedException("EMP3 access denied");
        }

        var accounts = db.queryForList(
                "SELECT ID FROM ACCOUNT "
                        + "WHERE USERNAME=? "
                        + "AND ENABLED=1 "
                        + "AND REGISTRATION_PENDING=0",
                auth.getName()
        );

        if (accounts.size() != 1) {
            throw new AccessDeniedException("EMP3 access denied");
        }


        Object accountId = accounts.getFirst().get("ID");

        if (!(accountId instanceof Number number)) {
            throw new AccessDeniedException("EMP3 access denied");
        }

        long actor = number.longValue();


        // DEVELOPER: read-only access across all organizations.
        // Write, approval and release still require explicit grants.
        boolean developerRead = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_DEVELOPER".equals(a.getAuthority()));

        if (developerRead) {
            var ids = db.queryForList(
                    "SELECT ID FROM E3_ORG WHERE DATASET_ID=?",
                    String.class,
                    dataset
            );

            if (ids.isEmpty() || ids.size() > 5000) {
                throw new AccessDeniedException("EMP3 access denied");
            }

            var developerMaps = db.queryForList(
                    "SELECT S.EMPLOYEE_ID FROM E3_SOURCE_MAP S "
                            + "JOIN E3_DATASET D ON D.DATASET_ID=S.DATASET_ID "
                            + "WHERE S.DATASET_ID=? "
                            + "AND S.SOURCE_MODULE='ACCOUNT' "
                            + "AND S.SOURCE_KEY=? "
                            + "AND D.KIND='LIVE'",
                    dataset,
                    Long.toString(actor)
            );

            String developerEmployee = developerMaps.size() == 1
                    ? (String) developerMaps.getFirst().get("EMPLOYEE_ID")
                    : null;

            return new Scope(
                    actor,
                    developerEmployee,
                    Set.copyOf(ids),
                    false,
                    false
            );
        }

        // Existing grant-based access for other roles and write actions.
        var grants = db.queryForList(
                "SELECT SCOPE_KIND,ORG_ID FROM E3_ACCESS_GRANT "
                        + "WHERE DATASET_ID=? "
                        + "AND ACTOR_ACCOUNT_ID=? "
                        + "AND CAPABILITY=? "
                        + "AND VALID_FROM<=TRUNC(SYSDATE) "
                        + "AND (VALID_TO IS NULL OR VALID_TO>TRUNC(SYSDATE)) "
                        + "AND VALID_FROM<=? "
                        + "AND (VALID_TO IS NULL OR VALID_TO>=?)",
                dataset,
                actor,
                capability,
                java.sql.Date.valueOf(start),
                java.sql.Date.valueOf(end)
        );

        if (grants.isEmpty()) {
            throw new AccessDeniedException("EMP3 access denied");
        }

        var maps = db.queryForList(
                "SELECT S.EMPLOYEE_ID FROM E3_SOURCE_MAP S "
                        + "JOIN E3_DATASET D ON D.DATASET_ID=S.DATASET_ID "
                        + "WHERE S.DATASET_ID=? "
                        + "AND S.SOURCE_MODULE='ACCOUNT' "
                        + "AND S.SOURCE_KEY=? "
                        + "AND D.KIND='LIVE'",
                dataset,
                Long.toString(actor)
        );

        String employee = maps.size() == 1
                ? (String) maps.getFirst().get("EMPLOYEE_ID")
                : null;

        var organizations = new HashSet<String>();
        boolean self = false;
        boolean assigned = false;


        for (var g : grants) {
            Object scopeKind = g.get("SCOPE_KIND");

            if (!(scopeKind instanceof String kind)) {
                throw new AccessDeniedException("Invalid scope");
            }

            switch (kind) {
                case "ORG" -> {
                    Object orgId = g.get("ORG_ID");
                    if (!(orgId instanceof String org)) {
                        throw new AccessDeniedException("Invalid organization");
                    }
                    organizations.add(org);
                }
                case "SELF" -> self = employee != null;
                case "ASSIGNED" -> assigned = employee != null;
                default -> throw new AccessDeniedException("Invalid scope");
            }
        }


        // Historical organization hierarchy.
        if (!organizations.isEmpty()) {
            var edges = db.queryForList(
                    "SELECT CHILD_ID,PARENT_ID FROM E3_ORG_PARENT P "
                            + "WHERE DATASET_ID=? "
                            + "AND NOT EXISTS ("
                            + "SELECT 1 FROM E3_ORG_PARENT N "
                            + "WHERE N.DATASET_ID=P.DATASET_ID "
                            + "AND N.SUPERSEDES_ID=P.ID) "
                            + "AND VALID_FROM<=? "
                            + "AND (VALID_TO IS NULL OR VALID_TO>=?)",
                    dataset,
                    java.sql.Date.valueOf(start),
                    java.sql.Date.valueOf(end)
            );

            if (edges.size() > 5000) {
                throw new AccessDeniedException("Scope limit");
            }

            boolean changed;

            do {
                changed = false;

                for (var e : edges) {

                    if (organizations.contains((String) e.get("PARENT_ID"))) {
                        changed |= organizations.add(
                                (String) e.get("CHILD_ID")
                        );
                    }
                }
            } while (changed);
        }

        if (organizations.isEmpty() && !self && !assigned) {
            throw new AccessDeniedException("EMP3 mapping required");
        }

        return new Scope(
                actor,
                employee,
                Set.copyOf(organizations),
                self,
                assigned
        );
    }

    public boolean has(
            String dataset,
            String capability,
            LocalDate start,
            LocalDate end
    ) {
        try {
            require(dataset, capability, start, end);
            return true;
        } catch (AccessDeniedException e) {
            return false;
        }
    }
}
