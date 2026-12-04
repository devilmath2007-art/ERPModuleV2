package jin.boot.erp.security;

import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** 한 SSE 연결의 전송/종료를 직렬화한다. 컨테이너 오류 이후 complete를 재호출하지 않는다. */
@Component
public class PermissionEvents {
    public record Changed(String username) {}
    public record ApprovalChanged() {}
    public static final String AUTHORIZED_STREAM = PermissionEvents.class.getName() + ".authorized";
    private final ConcurrentHashMap<String, Set<Connection>> subscribers = new ConcurrentHashMap<>();
    private final AtomicLong failedConnections = new AtomicLong();
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PermissionEvents.class);
    protected SseEmitter newEmitter() { return new SseEmitter(600_000L); }
    public SseEmitter subscribe(String username) { return subscribe(username, false, null, () -> true); }
    public SseEmitter subscribe(String username, boolean developer, HttpSession session) {
        return subscribe(username, developer, session.getId(), () -> {
            try { session.getCreationTime(); return true; } catch (IllegalStateException expired) { return false; }
        });
    }
    public SseEmitter subscribe(String username, boolean developer, String sessionId, BooleanSupplier valid) {
        var connection = new Connection(username, developer, sessionId, valid, newEmitter());
        subscribers.compute(username, (key, existing) -> {
            var set = existing == null ? ConcurrentHashMap.<Connection>newKeySet() : existing;
            set.add(connection); return set;
        });
        connection.emitter.onCompletion(connection::retire);
        connection.emitter.onTimeout(connection::retire); // 컨테이너가 timeout 완료를 처리한다.
        connection.emitter.onError(error -> connection.retire());
        connection.send(SseEmitter.event().name("ready").data("ready").reconnectTime(3000));
        return connection.emitter;
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void changed(Changed event) {
        var connections = subscribers.get(event.username());
        if (connections != null) connections.forEach(c -> c.send(SseEmitter.event().name("permissions-changed").data("changed")));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void approvalChanged(ApprovalChanged event) {
        subscribers.values().forEach(set -> set.forEach(c -> {
            if (c.developer) c.send(SseEmitter.event().name("approval-pending-changed").data("changed"));
        }));
    }
    @Scheduled(fixedDelay = 25_000)
    public void heartbeat() {
        subscribers.values().forEach(set -> set.forEach(c -> c.send(SseEmitter.event().comment("keepalive"))));
    }
    public void closeSession(String sessionId) {
        closeSession(sessionId, false);
    }
    public void closeSession(String sessionId, boolean logout) {
        if (sessionId != null) subscribers.values().forEach(set -> set.forEach(c -> {
            if (sessionId.equals(c.sessionId)) c.finish(logout ? "logout" : "ended");
        }));
    }
    public void closeUser(String username) {
        var connections = subscribers.get(username);
        if (connections != null) connections.forEach(Connection::finish);
    }
    public int connectionCount() { return subscribers.values().stream().mapToInt(Set::size).sum(); }
    public long failureCount() { return failedConnections.get(); }
    private final class Connection {
        final String username, sessionId; final boolean developer; final BooleanSupplier valid;
        final SseEmitter emitter; boolean closed;
        Connection(String username, boolean developer, String sessionId, BooleanSupplier valid, SseEmitter emitter) {
            this.username=username; this.developer=developer; this.sessionId=sessionId; this.valid=valid; this.emitter=emitter;
        }
        synchronized void retire() {
            closed = true;
            subscribers.computeIfPresent(username, (key, set) -> { set.remove(this); return set.isEmpty() ? null : set; });
        }
        synchronized void send(SseEmitter.SseEventBuilder event) {
            if (closed) return;
            try {
                if (!valid.getAsBoolean()) { finish(); return; }
                emitter.send(event);
            }
            catch (IOException | IllegalStateException disconnected) { failedConnections.incrementAndGet(); retire(); }
            catch (RuntimeException unexpected) {
                failedConnections.incrementAndGet(); retire();
                log.warn("SSE connection retired after unexpected transport failure: {}", unexpected.getClass().getSimpleName());
            }
        }
        synchronized void finish() {
            finish("ended");
        }
        synchronized void finish(String reason) {
            if (closed) return;
            retire(); // 먼저 송신 대상에서 제거하여 heartbeat와의 경합을 막는다.
            try {
                emitter.send(SseEmitter.event().name("session-ended").data(reason));
                emitter.complete(); // 정상 종료만 한 번. 실패하면 complete 재시도하지 않는다.
            } catch (IOException | IllegalStateException disconnected) { failedConnections.incrementAndGet(); }
            catch (RuntimeException unexpected) {
                failedConnections.incrementAndGet();
                log.warn("SSE connection closed after unexpected transport failure: {}", unexpected.getClass().getSimpleName());
            }
        }
    }
    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    static class Scheduling {
        @org.springframework.context.annotation.Bean
        org.springframework.boot.web.servlet.ServletListenerRegistrationBean<jakarta.servlet.http.HttpSessionListener> sseSessionCleanup(PermissionEvents events) {
            return new org.springframework.boot.web.servlet.ServletListenerRegistrationBean<>(new jakarta.servlet.http.HttpSessionListener() {
                @Override public void sessionDestroyed(jakarta.servlet.http.HttpSessionEvent event) { events.closeSession(event.getSession().getId()); }
            });
        }
    }
}
