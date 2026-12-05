package jin.boot.erp;

import jin.boot.erp.security.PermissionEvents;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class SseResilienceTest {
    static class Events extends PermissionEvents {
        Queue<SseEmitter> emitters=new ArrayDeque<>();
        Events(UserDetailsService users,boolean async){super(users,async);}
        @Override protected SseEmitter newEmitter(){return emitters.remove();}
    }
    @Test void aBlockedTransportDoesNotBlockAnotherRecipient() throws Exception {
        var events=new Events(name->User.withUsername(name).password("unused").roles("OPERATOR").build(),true);
        var slow=mock(SseEmitter.class);var fast=mock(SseEmitter.class);events.emitters.add(slow);events.emitters.add(fast);
        events.subscribe("slow");events.subscribe("fast");clearInvocations(slow,fast);
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        doAnswer(call->{entered.countDown();release.await(3,TimeUnit.SECONDS);return null;}).when(slow).send(any(SseEmitter.SseEventBuilder.class));
        try {
            events.changed(new PermissionEvents.Changed("slow"));assertThat(entered.await(2,TimeUnit.SECONDS)).isTrue();
            events.changed(new PermissionEvents.Changed("fast"));verify(fast,timeout(1000)).send(any(SseEmitter.SseEventBuilder.class));
            CompletableFuture.runAsync(events::shutdown).get(1,TimeUnit.SECONDS);
            assertThat(events.connectionCount()).isZero();
        }finally{release.countDown();events.shutdown();}
    }
    @Test void approvalAudienceRefreshesOncePerUserAndDisabledSessionsAreClosed() throws Exception {
        AtomicBoolean enabled=new AtomicBoolean(true);
        var users=mock(UserDetailsService.class);when(users.loadUserByUsername("same")).thenAnswer(c->User.withUsername("same").password("unused").roles("USER").disabled(!enabled.get()).build());
        var events=new Events(users,false);var a=mock(SseEmitter.class);var b=mock(SseEmitter.class);events.emitters.add(a);events.emitters.add(b);
        events.subscribe("same",true,"one",()->true);events.subscribe("same",true,"two",()->true);clearInvocations(a,b);
        events.approvalChanged(new PermissionEvents.ApprovalChanged());verify(users,times(1)).loadUserByUsername("same");verifyNoInteractions(a,b);
        enabled.set(false);events.heartbeat();assertThat(events.connectionCount()).isZero();verify(a).complete();verify(b).complete();events.shutdown();
    }
    @Test void closingContextReleasesEmittersAndRejectsNewSubscribers() {
        var events=new Events(null,false);var emitter=mock(SseEmitter.class);events.emitters.add(emitter);events.subscribe("synthetic");
        events.shutdown();assertThat(events.connectionCount()).isZero();verify(emitter).complete();
        assertThatThrownBy(()->events.subscribe("another")).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    }
}
