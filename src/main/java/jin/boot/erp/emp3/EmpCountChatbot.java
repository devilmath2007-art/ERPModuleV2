
package jin.boot.erp.emp3;

import jakarta.servlet.http.HttpSession;
import java.time.*;
import java.util.*;
import jin.boot.erp.analytics.AnalyticsClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import static org.springframework.http.HttpStatus.*;

/** I01 direct primary headcount only. Python interpretations never authorize work. */
@RestController
@RequestMapping("/api/chatbot/emp-count")
public class EmpCountChatbot {
    private final Emp3Service service;
    private final Emp3Workspace workspace;
    private final AnalyticsClient python;
    private final boolean enabled;
    private static final String SESSION = "I01_COUNT";

    public EmpCountChatbot(
            Emp3Service service,
            Emp3Workspace workspace,
            AnalyticsClient python,
            @Value("${ERP_CHATBOT_ENABLED:false}") boolean enabled
    ) {
        this.service = service;
        this.workspace = workspace;
        this.python = python;
        this.enabled = enabled;
    }

    public record Request(
            String dataset,
            LocalDate asOf,
            String message,
            long revision
    ) {}

    static final class State {
        final String owner, dataset, version = UUID.randomUUID().toString();
        final LocalDate asOf;
        final Emp3Policy.Scope scope;
        final List<Map<String, String>> organizations;
        final List<String> messages = new ArrayList<>();
        long revision;

        State(
                String owner,
                String dataset,
                LocalDate asOf,
                Emp3Policy.Scope scope,
                List<Map<String, String>> orgs
        ) {
            this.owner = owner;
            this.dataset = dataset;
            this.asOf = asOf;
            this.scope = scope;
            this.organizations = List.copyOf(orgs);
        }
    }

    @PostMapping("/reset")
    public ResponseEntity<?> reset(HttpSession session) {
        var auth = SecurityContextHolder.getContext().getAuthentication();

        // DEVELOPER and OPERATOR only.
        if (auth == null
                || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(a ->
                "ROLE_DEVELOPER".equals(a.getAuthority())
                        || "ROLE_OPERATOR".equals(a.getAuthority()))) {
            throw new AccessDeniedException("I01 denied");
        }

        synchronized (session) {
            session.removeAttribute(SESSION);
            return ResponseEntity.ok()
                    .cacheControl(org.springframework.http.CacheControl.noStore())
                    .body(Map.of("status", "RESET", "revision", 0));
        }
    }

    @PostMapping
    public ResponseEntity<?> turn(
            @RequestBody Request request,
            HttpSession session
    ) {
        synchronized (session) {
            try {
                return ResponseEntity.ok()
                        .cacheControl(org.springframework.http.CacheControl.noStore())
                        .body(process(request, session));
            } catch (AccessDeniedException denied) {
                session.removeAttribute(SESSION);
                throw denied;
            }
            // Dependency failure leaves the previous confirmed transcript/revision intact.
        }
    }

    @SuppressWarnings("unchecked")
    Map<String, Object> process(Request request, HttpSession session) {
        var auth = SecurityContextHolder.getContext().getAuthentication();

        // Server-side role check, including direct invocation outside URL filtering.
        if (auth == null
                || !auth.isAuthenticated()
                || auth.getAuthorities().stream().noneMatch(a ->
                "ROLE_DEVELOPER".equals(a.getAuthority())
                        || "ROLE_OPERATOR".equals(a.getAuthority()))) {
            throw new AccessDeniedException("I01 denied");
        }

        if (!enabled) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "I01 disabled");
        }

        if (request == null
                || request.message() == null
                || request.message().isBlank()
                || request.message().length() > 1000
                || request.revision() < 0) {
            throw new IllegalArgumentException("Invalid request");
        }

        if (request.dataset() == null || request.asOf() == null) {
            return Map.of(
                    "status", "CLARIFICATION_REQUIRED",
                    "missing_required", List.of("dataset", "asOf"),
                    "revision", request.revision()
            );
        }

        Emp3Service.id(request.dataset());
        LocalDate end = request.asOf().plusDays(1);

        var policy = service.policy();
        var access = policy.require(
                request.dataset(),
                "HR_PROFILE_READ",
                request.asOf(),
                end
        );

        var state = (State) session.getAttribute(SESSION);

        if (state != null
                && (!state.owner.equals(auth.getName())
                || !state.scope.equals(access))) {
            session.removeAttribute(SESSION);
            throw new ResponseStatusException(CONFLICT, "Context invalidated");
        }

        if (request.revision() != (state == null ? 0 : state.revision)) {
            throw new ResponseStatusException(CONFLICT, "Stale revision");
        }

        if (state != null
                && (!state.dataset.equals(request.dataset())
                || !state.asOf.equals(request.asOf()))) {
            throw new ResponseStatusException(
                    CONFLICT, "Explicit new context required"
            );
        }

        // Existing scoped, audited organization list.
        // No employee/chart data is sent to Python.
        List<Map<String, String>> orgs = workspace
                .rows(request.dataset(), "org", request.asOf())
                .stream()
                .map(o -> Map.of(
                        "id", o.get("ID").toString(),
                        "name", o.get("NAME").toString()
                ))
                .toList();

        if (orgs.isEmpty()) {
            throw new AccessDeniedException("I01 denied");
        }

        if (state == null) {
            state = new State(
                    auth.getName(),
                    request.dataset(),
                    request.asOf(),
                    access,
                    orgs
            );
        } else if (!state.organizations.equals(orgs)) {
            session.removeAttribute(SESSION);
            throw new ResponseStatusException(CONFLICT, "Candidates changed");
        }

        if (state.messages.size() >= 16) {
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY, "Turn limit");
        }

        var messages = new ArrayList<>(state.messages);
        messages.add(request.message());

        String requestId = UUID.randomUUID().toString();

        var value = python.interpret(Map.of(
                "requestId", requestId,
                "dataset", state.dataset,
                "businessDate", LocalDate.now(
                        ZoneId.of("Asia/Seoul")
                ).toString(),
                "candidateVersion", state.version,
                "organizations", state.organizations,
                "messages", messages
        ));

        validate(value, requestId, state);

        // Reauthorize after interpretation, immediately before the business read.
        if (!access.equals(policy.require(
                state.dataset,
                "HR_PROFILE_READ",
                state.asOf,
                end
        ))) {
            throw new AccessDeniedException("I01 scope changed");
        }

        String status = value.get("status").asText();

        if (!status.equals("ANALYSIS_READY")) {
            finish(state, request.message(), session);
            return Map.of(
                    "status", status,
                    "revision", state.revision,
                    "budget_used", value.get("budget_used").asInt(),
                    "max_clarifications", 3,
                    "missing_required", strings(value.get("missing_required")),
                    "message", value.get("message").asText()
            );
        }

        if ("DEPT_LIST".equals(value.path("intent").asText())) {
            // Python organizations means selected IDs, not the authorized candidate snapshot.
            if (!strings(value.get("operations")).equals(List.of("LIST"))
                    || !strings(value.get("measures")).isEmpty()
                    || !strings(value.get("missing_required")).isEmpty()
                    || value.get("organizations").size() > 1
                    || !(value.get("as_of").isNull()
                    || value.get("as_of").isString() && state.asOf.toString().equals(value.get("as_of").asText()))) {
                throw new ResponseStatusException(BAD_GATEWAY, "Invalid organization list interpretation");
            }
            String selectedId = null;
            if (!value.get("organizations").isEmpty()) {
                var selectedOrg = value.get("organizations").get(0);
                if (!selectedOrg.isObject() || selectedOrg.size() != 2
                        || !selectedOrg.path("dataset").isString() || !state.dataset.equals(selectedOrg.path("dataset").asText())
                        || !selectedOrg.path("id").isString()) {
                    throw new ResponseStatusException(BAD_GATEWAY, "Invalid organization");
                }
                selectedId = selectedOrg.path("id").asText();
                if (!access.organizations().contains(selectedId)
                        || state.organizations.stream().noneMatch(o -> o.get("id").equals(selectedOrg.path("id").asText()))) {
                    throw new AccessDeniedException("I02 denied");
                }
            }
            // Existing audited pagination: 100 per page, max 500; overflow fails instead of truncating.
            List<Map<String, String>> currentOrgs = workspace.rows(state.dataset, "org", state.asOf).stream()
                    .map(o -> Map.of("id", o.get("ID").toString(), "name", o.get("NAME").toString())).toList();
            if (!access.equals(policy.require(state.dataset, "HR_PROFILE_READ", state.asOf, end))) {
                throw new AccessDeniedException("I02 scope changed");
            }
            if (!currentOrgs.equals(state.organizations)) {
                session.removeAttribute(SESSION);
                throw new ResponseStatusException(CONFLICT, "Candidates changed");
            }
            String requestedId = selectedId;
            var organizations = currentOrgs.stream()
                    .filter(o -> access.organizations().contains(o.get("id")))
                    .filter(o -> requestedId == null || requestedId.equals(o.get("id"))).toList();
            if (requestedId != null && organizations.size() != 1) {
                throw new AccessDeniedException("I02 denied");
            }
            finish(state, request.message(), session);
            return Map.of("status", "DEPT_LIST_RESULT", "revision", state.revision,
                    "dataset", state.dataset, "asOf", state.asOf, "organizations", organizations,
                    "organizationScope", requestedId == null ? "AUTHORIZED" : "SELECTED",
                    "includeDescendants", false, "complete", true);
        }

        if (!"EMP_COUNT".equals(value.path("intent").asText())
                || !strings(value.get("operations")).equals(List.of("COUNT"))
                || !strings(value.get("measures")).equals(List.of("HEADCOUNT"))
                || !state.asOf.toString().equals(value.path("as_of").asText())
                || value.get("organizations").size() != 1) {
            finish(state, request.message(), session);
            return Map.of(
                    "status", "UNSUPPORTED",
                    "revision", state.revision
            );
        }

        var org = value.get("organizations").get(0);

        if (!org.path("dataset").isString()
                || !org.path("id").isString()
                || !state.dataset.equals(org.path("dataset").asText())
                || org.size() != 2) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid organization"
            );
        }

        String orgId = org.path("id").asText();

        if (state.organizations.stream()
                .noneMatch(o -> o.get("id").equals(orgId))
                || !access.organizations().contains(orgId)) {
            throw new AccessDeniedException("I01 denied");
        }

        var chart = workspace.chart(state.dataset, state.asOf);
        var nodes = (List<Map<String, Object>>) chart.get("organizations");

        var selected = nodes.stream()
                .filter(o -> orgId.equals(o.get("id")))
                .toList();

        if (selected.size() != 1
                || !state.asOf.equals(chart.get("asOf"))) {
            throw new ResponseStatusException(BAD_GATEWAY, "Invalid chart");
        }

        var node = selected.getFirst();
        Object headcount = node.get("headcount");

        if (!(headcount instanceof Number number)
                || number.longValue() < 0) {
            throw new ResponseStatusException(BAD_GATEWAY, "Invalid count");
        }

        // Chart/list audited every page.
        // Audit failure throws before any count response.
        if (!access.equals(policy.require(
                state.dataset,
                "HR_PROFILE_READ",
                state.asOf,
                end
        ))) {
            throw new AccessDeniedException("I01 scope changed");
        }

        finish(state, request.message(), session);

        return Map.of(
                "status", "COUNT_RESULT",
                "revision", state.revision,
                "organization", node.get("label"),
                "asOf", state.asOf,
                "headcount", headcount,
                "countBasis", "허용 범위 내 기준일 재직자·직접 주 소속 인원(중복 제외)",
                "synthetic", state.dataset.startsWith("SYN-")
        );
    }

    static void finish(
            State state,
            String message,
            HttpSession session
    ) {
        state.messages.add(message);
        state.revision++;
        session.setAttribute(SESSION, state);
    }

    static List<String> strings(JsonNode node) {
        if (node == null || !node.isArray()) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid interpretation"
            );
        }

        var result = new ArrayList<String>();

        for (var item : node) {
            if (!item.isString()) {
                throw new ResponseStatusException(
                        BAD_GATEWAY, "Invalid interpretation"
                );
            }
            result.add(item.asText());
        }

        return result;
    }

    static void validate(JsonNode value, String id, State state) {
        Set<String> fields = Set.of(
                "apiVersion", "requestId", "dataset", "candidateVersion",
                "status", "intent", "operations", "as_of", "measures",
                "message", "organizations", "missing_required",
                "budget_used", "max_clarifications", "gate_allowed"
        );

        if (value == null
                || !value.isObject()
                || value.size() != fields.size()
                || !fields.stream().allMatch(value::has)
                || !value.path("apiVersion").isIntegralNumber()
                || value.path("apiVersion").asInt() != 1
                || !id.equals(value.path("requestId").asText())
                || !state.dataset.equals(value.path("dataset").asText())
                || !state.version.equals(value.path("candidateVersion").asText())
                || !value.path("gate_allowed").isBoolean()
                || value.path("gate_allowed").asBoolean()
                || !value.path("budget_used").isIntegralNumber()
                || value.path("budget_used").bigIntegerValue().signum() < 0
                || value.path("budget_used").bigIntegerValue()
                .compareTo(java.math.BigInteger.valueOf(3)) > 0
                || !value.path("max_clarifications").isIntegralNumber()
                || value.path("max_clarifications").asInt() != 3
                || !value.path("message").isString()
                || value.path("message").asText().length() > 2000
                || !value.path("organizations").isArray()
                || !Set.of(
                "ANALYSIS_READY",
                "CLARIFICATION_REQUIRED",
                "ENTITY_CONFIRMATION_REQUIRED",
                "ASK_SWITCH_CONFIRMATION",
                "RESUME_PREVIOUS",
                "CLARIFICATION_LIMIT",
                "TARGET_UNRESOLVED",
                "UNSUPPORTED",
                "IN_DOMAIN_UNSUPPORTED",
                "OUT_OF_SCOPE",
                "CANCELLED",
                "WELCOME"
        ).contains(value.path("status").asText())) {
            throw new ResponseStatusException(
                    BAD_GATEWAY, "Invalid interpretation"
            );
        }

        strings(value.get("operations"));
        strings(value.get("measures"));
        strings(value.get("missing_required"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<?> denied() {
        return ResponseEntity.status(403)
                .body(Map.of("code", "I01_DENIED"));
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> rejected(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("code", "I01_REJECTED"));
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            DateTimeException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class
    })
    ResponseEntity<?> invalid() {
        return ResponseEntity.badRequest()
                .body(Map.of("code", "I01_INVALID_INPUT"));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<?> database() {
        return ResponseEntity.status(503)
                .body(Map.of("code", "I01_UNAVAILABLE"));
    }
}
