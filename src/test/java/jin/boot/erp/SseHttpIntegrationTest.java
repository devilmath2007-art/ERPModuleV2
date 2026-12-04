package jin.boot.erp;

import jin.boot.erp.security.PermissionEvents;
import java.net.URI;
import java.net.http.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import static org.assertj.core.api.Assertions.*;

/** 실제 내장 Tomcat/HTTP 소켓. 계정은 기존 모의 로그인 픽스처, Oracle 쓰기 없음. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="erp.bootstrap.enabled=false")
@Import(SecurityTestAccounts.class)
class SseHttpIntegrationTest {
    @LocalServerPort int port;
    @Autowired PermissionEvents events;
    HttpRequest request(String path){return HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).GET().build();}
    @Test void logoutCompletesAlreadyStartedStreamThroughRealContainerWithoutSecurityRedispatchFailure() throws Exception {
        var client=SecurityTestAccounts.login(port,true,"operator-read-test");int before=events.connectionCount();
        var response=client.send(request("/api/auth/events"),HttpResponse.BodyHandlers.ofInputStream());
        assertThat(response.statusCode()).isEqualTo(200);
        try(var stream=response.body()) {
            // 브라우저처럼 연결 시점부터 소비한다. 종료 후 읽기 시작하는 지연 소비는 피한다.
            var end=java.util.concurrent.CompletableFuture.supplyAsync(()->{try{return new String(stream.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);}catch(java.io.IOException e){throw new RuntimeException(e);}});
            assertThat(events.connectionCount()).isEqualTo(before+1);
            var token=client.send(request("/api/csrf"),HttpResponse.BodyHandlers.ofString());
            var csrf=new tools.jackson.databind.ObjectMapper().readTree(token.body());
            var logout=client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/logout"))
                    .header(csrf.get("headerName").asText(),csrf.get("token").asText()).POST(HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.discarding());
            assertThat(logout.statusCode()).isEqualTo(302);
            assertThat(events.connectionCount()).isEqualTo(before);
            // 종료된 연결에 heartbeat를 재전송하지 않으며 HTTP 스트림은 EOF가 된다.
            events.heartbeat();
            assertThat(end.get(5,java.util.concurrent.TimeUnit.SECONDS).contains("data:logout")).isTrue();
        }
        assertThat(client.send(request("/api/auth/me"),HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(401);
    }
    @Test void abortedBrowserSocketIsRetiredAndDoesNotReceiveRepeatedHeartbeats() throws Exception {
        var client=SecurityTestAccounts.login(port,false,"operator-read-test");int before=events.connectionCount();
        var response=client.send(request("/api/auth/events"),HttpResponse.BodyHandlers.ofInputStream());
        response.body().close();
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while(events.connectionCount()>before && System.nanoTime()<deadline){events.heartbeat();Thread.sleep(30);}
        assertThat(events.connectionCount()).isEqualTo(before);
        long failures=events.failureCount();events.heartbeat();events.heartbeat();assertThat(events.failureCount()).isEqualTo(failures);
    }
}
