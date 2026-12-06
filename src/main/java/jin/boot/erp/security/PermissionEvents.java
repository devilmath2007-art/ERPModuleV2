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
    private final org.springframework.security.core.userdetails.UserDetailsService users;
    private final java.util.concurrent.Executor dispatcher;
    private final java.util.concurrent.ThreadPoolExecutor pool;
    private volatile boolean closing;
    public PermissionEvents(){this(null,false);}
    @org.springframework.beans.factory.annotation.Autowired
    public PermissionEvents(org.springframework.beans.factory.ObjectProvider<org.springframework.security.core.userdetails.UserDetailsService> users){this(users.getIfAvailable(),true);}
    public PermissionEvents(org.springframework.security.core.userdetails.UserDetailsService users,boolean asynchronous){
        this.users=users;
        pool=asynchronous?new java.util.concurrent.ThreadPoolExecutor(4,4,0,java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.ArrayBlockingQueue<>(128),r->{var t=new Thread(r,"erp-sse-send");t.setDaemon(true);return t;}):null;
        dispatcher=pool==null?Runnable::run:pool;
    }
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PermissionEvents.class);
    protected SseEmitter newEmitter() { return new SseEmitter(600_000L); }
    public SseEmitter subscribe(String username) { return subscribe(username, false, null, () -> true); }
    public SseEmitter subscribe(String username, boolean developer, HttpSession session) {
        return subscribe(username, developer, session.getId(), () -> {
            try { session.getCreationTime(); return true; } catch (IllegalStateException expired) { return false; }
        });
    }
    public SseEmitter subscribe(String username, boolean developer, String sessionId, BooleanSupplier valid) {
        if(closing)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"서버 종료 중입니다.");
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
        refreshEligibility(event.username());
        var connections = subscribers.get(event.username());
        if (connections != null) connections.forEach(c -> c.schedule(1));
    }
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void approvalChanged(ApprovalChanged event) {
        subscribers.keySet().forEach(this::refreshEligibility);
        subscribers.values().forEach(set -> set.forEach(c -> {
            if (c.developer) c.schedule(2);
        }));
    }
    @Scheduled(fixedDelay = 25_000)
    public void heartbeat() {
        subscribers.keySet().forEach(this::refreshEligibility);
        subscribers.values().forEach(set -> set.forEach(c -> c.schedule(4)));
    }
    private void refreshEligibility(String username){
        if(users==null)return;
        try{
            var user=users.loadUserByUsername(username);
            if(!user.isEnabled()||!user.isAccountNonExpired()||!user.isAccountNonLocked()||!user.isCredentialsNonExpired()) {closeUser(username);return;}
            boolean developer=user.getAuthorities().stream().anyMatch(a->a.getAuthority().equals("ROLE_DEVELOPER"));
            var set=subscribers.get(username);if(set!=null)set.forEach(c->c.developer=developer);
        }catch(RuntimeException unavailable){closeUser(username);}
    }
    @org.springframework.context.event.EventListener(org.springframework.context.event.ContextClosedEvent.class)
    public void shutdown(){
        closing=true;subscribers.values().forEach(set->set.forEach(Connection::finish));
        if(pool!=null)pool.shutdown(); // Never wait for a transport write in the context-close thread.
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
    public Set<String> activeUsernames(){return Set.copyOf(subscribers.keySet());}
    public void invalidateEmp3(String username){var set=subscribers.get(username);if(set!=null)set.forEach(c->c.schedule(8));}
    public long failureCount() { return failedConnections.get(); }
    private final class Connection {
        final String username, sessionId; volatile boolean developer; final BooleanSupplier valid;
        final SseEmitter emitter; volatile boolean closed;
        final java.util.concurrent.atomic.AtomicInteger pending=new java.util.concurrent.atomic.AtomicInteger();
        final java.util.concurrent.atomic.AtomicBoolean scheduled=new java.util.concurrent.atomic.AtomicBoolean();
        final java.util.concurrent.atomic.AtomicInteger termination=new java.util.concurrent.atomic.AtomicInteger();
        Connection(String username, boolean developer, String sessionId, BooleanSupplier valid, SseEmitter emitter) {
            this.username=username; this.developer=developer; this.sessionId=sessionId; this.valid=valid; this.emitter=emitter;
        }
        void schedule(int kind){
            if(closed||closing)return;
            pending.getAndUpdate(bits->bits|kind);
            if(!scheduled.compareAndSet(false,true))return;
            try{dispatcher.execute(()->{
                try{
                    int bits;
                    while(!closed&&(bits=pending.getAndSet(0))!=0){
                        if((bits&1)!=0)send(SseEmitter.event().name("permissions-changed").data("changed"));
                        if((bits&2)!=0&&developer)send(SseEmitter.event().name("approval-pending-changed").data("changed"));
                        if((bits&4)!=0)send(SseEmitter.event().comment("keepalive"));
                        if((bits&8)!=0)send(SseEmitter.event().name("emp3-changed").data("changed"));
                    }
                }finally{scheduled.set(false);if(pending.get()!=0&&!closed&&!closing)schedule(0);}
            });}catch(java.util.concurrent.RejectedExecutionException full){scheduled.set(false);failedConnections.incrementAndGet();retire();}
        }
        void retire() {
            termination.set(2);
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
        void finish() {
            finish("ended");
        }
        void finish(String reason) {
            if (closed || !termination.compareAndSet(0,1)) return;
            closed=true;
            subscribers.computeIfPresent(username,(key,set)->{set.remove(this);return set.isEmpty()?null:set;});
            try { dispatcher.execute(()->{
              if(termination.get()!=1)return;
              try {
                emitter.send(SseEmitter.event().name("session-ended").data(reason));
                emitter.complete(); // 정상 종료만 한 번. 실패하면 complete 재시도하지 않는다.
              } catch (IOException | IllegalStateException disconnected) { failedConnections.incrementAndGet(); }
              catch (RuntimeException unexpected) {
                failedConnections.incrementAndGet();
                log.warn("SSE connection closed after unexpected transport failure: {}", unexpected.getClass().getSimpleName());
              }
            }); } catch(java.util.concurrent.RejectedExecutionException full){failedConnections.incrementAndGet();}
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
