package jin.boot.erp;

import jin.boot.erp.security.*;
import java.util.*;
import java.io.IOException;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.mock.web.*;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SseRegressionTest {
    @Configuration(proxyBeanMethods=false) @EnableWebMvc @EnableWebSecurity
    @Import({SecurityConfig.class,PermissionEventsController.class})
    static class Config {
        @Bean PermissionEvents events() { return new TestEvents(); }
        @Bean UserDetailsService users() { return name -> User.withUsername(name).password("unused").roles("OPERATOR").build(); }
    }
    AnnotationConfigWebApplicationContext context; MockMvc mvc;
    @BeforeEach void setup() {
        context=new AnnotationConfigWebApplicationContext();context.setServletContext(new MockServletContext());
        context.register(Config.class);context.refresh();mvc=MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }
    @AfterEach void close(){context.close();}
    static class TestEvents extends PermissionEvents {
        final java.util.Queue<SseEmitter> emitters=new java.util.ArrayDeque<>();
        @Override protected SseEmitter newEmitter(){return emitters.isEmpty()?super.newEmitter():emitters.remove();}
    }
    @Test void failedHeartbeatMustNotCompleteAnAlreadyErroredAsyncContext() throws Exception {
        var events=(TestEvents)context.getBean(PermissionEvents.class);var emitter=mock(SseEmitter.class);
        events.emitters.add(emitter);events.subscribe("operator");clearInvocations(emitter);
        doThrow(new IOException("simulated disconnected socket")).when(emitter).send(any(SseEmitter.SseEventBuilder.class));
        doThrow(new IllegalStateException("simulated unusable AsyncContext")).when(emitter).complete();
        assertThatCode(events::heartbeat).doesNotThrowAnyException();
        verify(emitter,never()).complete();assertThat(events.connectionCount()).isZero();
        events.heartbeat();verify(emitter,times(1)).send(any(SseEmitter.SseEventBuilder.class));
    }
    @Test void completedCommittedSseRedispatchMustNotAuthorizeAgainAsAnonymous() throws Exception {
        var result=mvc.perform(get("/api/auth/events").with(user("operator").roles("OPERATOR"))).andExpect(request().asyncStarted()).andReturn();
        context.getBean(PermissionEvents.class).closeUser("operator");
        assertThat(result.getResponse().isCommitted()).isTrue();
        mvc.perform(servlet -> anonymous().postProcessRequest(asyncDispatch(result).buildRequest(servlet))).andExpect(status().isOk());
    }
    @Test void anonymousInitialOrUnmarkedAsyncAndOtherApisAreStillProtected() throws Exception {
        mvc.perform(get("/api/auth/events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/events").with(request -> {request.setDispatcherType(jakarta.servlet.DispatcherType.ASYNC);return request;})).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/accounts").with(request -> {request.setDispatcherType(jakarta.servlet.DispatcherType.ASYNC);return request;})
                .requestAttr(PermissionEvents.AUTHORIZED_STREAM,true)).andExpect(status().isUnauthorized());
    }
    @Test void oneBrokenConnectionCannotStopHeartbeatForOtherSessions() throws Exception {
        var events=(TestEvents)context.getBean(PermissionEvents.class);var broken=mock(SseEmitter.class);var good=mock(SseEmitter.class);
        events.emitters.add(broken);events.emitters.add(good);events.subscribe("a");events.subscribe("b");clearInvocations(broken,good);
        doThrow(new IllegalStateException("container already errored")).when(broken).send(any(SseEmitter.SseEventBuilder.class));
        events.heartbeat();events.heartbeat();
        verify(broken,times(1)).send(any(SseEmitter.SseEventBuilder.class));verify(broken,never()).complete();
        verify(good,times(2)).send(any(SseEmitter.SseEventBuilder.class));assertThat(events.connectionCount()).isEqualTo(1);
    }
    @Test void callbacksRetireWithoutCompletingOrResendingErroredAndTimedOutEmitters() throws Exception {
        for(String callback:List.of("completion","timeout","error")){
            var events=(TestEvents)context.getBean(PermissionEvents.class);var emitter=mock(SseEmitter.class);
            var completion=org.mockito.ArgumentCaptor.forClass(Runnable.class);var timeout=org.mockito.ArgumentCaptor.forClass(Runnable.class);
            @SuppressWarnings("unchecked") var error=org.mockito.ArgumentCaptor.forClass(java.util.function.Consumer.class);
            events.emitters.add(emitter);events.subscribe("test");
            verify(emitter).onCompletion(completion.capture());verify(emitter).onTimeout(timeout.capture());verify(emitter).onError(error.capture());
            clearInvocations(emitter);
            if(callback.equals("completion"))completion.getValue().run();else if(callback.equals("timeout"))timeout.getValue().run();else error.getValue().accept(new IOException("abort"));
            events.heartbeat();events.changed(new PermissionEvents.Changed("test"));events.closeUser("test");
            verifyNoInteractions(emitter);assertThat(events.connectionCount()).isZero();
        }
    }
    @Test void expiryAndLogoutRetireOnlyTheirSessionAndCloseOnce() throws Exception {
        var events=(TestEvents)context.getBean(PermissionEvents.class);var first=mock(SseEmitter.class);var second=mock(SseEmitter.class);
        var session=new MockHttpSession();
        events.emitters.add(first);events.emitters.add(second);
        events.subscribe("same",false,session);events.subscribe("same",false,"second",()->true);
        clearInvocations(first,second);session.invalidate();events.heartbeat();events.heartbeat();
        verify(first,times(1)).complete();assertThat(events.connectionCount()).isEqualTo(1);
        events.closeSession("second");events.closeSession("second");verify(second,times(1)).complete();assertThat(events.connectionCount()).isZero();
    }
    @Test void developerOnlyApprovalEventsShareTheSameAuthenticatedStream() throws Exception {
        var developer=mvc.perform(get("/api/auth/events").with(user("dev").roles("DEVELOPER"))).andReturn();
        var operator=mvc.perform(get("/api/auth/events").with(user("operator").roles("OPERATOR"))).andReturn();
        context.getBean(PermissionEvents.class).approvalChanged(new PermissionEvents.ApprovalChanged());
        assertThat(developer.getResponse().getContentAsString().contains("approval-pending-changed")).isTrue();
        assertThat(operator.getResponse().getContentAsString().contains("approval-pending-changed")).isFalse();
        mvc.perform(get("/api/admin/accounts/pending").with(user("operator").roles("OPERATOR"))).andExpect(status().isForbidden());
        context.getBean(PermissionEvents.class).closeUser("dev");context.getBean(PermissionEvents.class).closeUser("operator");
    }
}
