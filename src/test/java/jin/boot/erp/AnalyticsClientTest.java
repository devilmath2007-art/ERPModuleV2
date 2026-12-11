package jin.boot.erp;

import com.sun.net.httpserver.HttpServer;
import jin.boot.erp.analytics.AnalyticsClient;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.*;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class AnalyticsClientTest {
    HttpServer server;java.util.concurrent.ExecutorService executor;
    ObjectMapper mapper=new ObjectMapper();String key="synthetic-"+"x".repeat(40);String url;
    AtomicReference<String> mode=new AtomicReference<>("ok");
    @BeforeEach void start() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);executor=Executors.newFixedThreadPool(2);server.setExecutor(executor);
        server.createContext("/internal/v1/emp2/distribution",exchange->{
            byte[] response;int code=200;
            var request=mapper.readTree(exchange.getRequestBody().readAllBytes());
            if(!key.equals(exchange.getRequestHeaders().getFirst("X-Internal-Key")))throw new IllegalStateException("Missing synthetic header");
            if(request.size()!=3||request.get("points")==null||request.get("bucketWidth")==null||request.get("requestId")==null)throw new IllegalStateException("Unexpected transmitted fields");
            if(mode.get().equals("slow"))try{Thread.sleep(6000);}catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            if(mode.get().equals("unauthorized")){code=401;response="private-backend-detail".getBytes();}
            else if(mode.get().equals("oversize"))response=new byte[1_048_577];
            else if(mode.get().equals("invalid"))response="private-backend-detail".getBytes();
            else response=mapper.writeValueAsBytes(Map.of("apiVersion",1,"requestId",mode.get().equals("wrong-id")?UUID.randomUUID().toString():request.get("requestId").asText(),
                "validCount",2,"buckets",List.of(Map.of("lower",0,"upper",1_000_000_000,"upperInclusive",true,"count",mode.get().equals("wrong-count")?1:2))));
            try{exchange.sendResponseHeaders(code,response.length);exchange.getResponseBody().write(response);}finally{exchange.close();}
        });server.start();url="http://127.0.0.1:"+server.getAddress().getPort();
    }
    @AfterEach void stop(){server.stop(0);executor.shutdownNow();}
    AnalyticsClient client(){return new AnalyticsClient(true,url,key,mapper);}
    @Test void onlyMinimalFieldsAndInternalHeaderAreSentAndResponseMatches() {
        assertThat(client().distribution(List.of(0L,1_000_000_000L),1_000_000_000L).get("validCount").asInt()).isEqualTo(2);
    }
    @Test void rejectsUntrustedUrlAndDisabledFeatureNeedsNoKey() {
        assertThatThrownBy(()->new AnalyticsClient(true,"http://external.invalid:8000",key,mapper)).hasMessageNotContaining(key).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(()->new AnalyticsClient(false,"not-used","",mapper).requireEnabled()).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(503));
    }
    @Test void invalidBackendNeverLeaksBodyOrCredentials() {
        for(String value:List.of("unauthorized","oversize","invalid","wrong-id","wrong-count")){
            mode.set(value);
            assertThatThrownBy(()->client().distribution(List.of(0L,1_000_000_000L),1_000_000_000L))
                .isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(value.equals("unauthorized")?503:502))
                .hasMessageNotContaining(key).hasMessageNotContaining("private-backend-detail");
        }
    }
    @Test void timeoutIsBoundedAndUnavailableBackendIs503() {
        mode.set("slow");long start=System.nanoTime();
        assertThatThrownBy(()->client().distribution(List.of(0L,1_000_000_000L),1_000_000_000L)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(504));
        assertThat(java.time.Duration.ofNanos(System.nanoTime()-start)).isLessThan(java.time.Duration.ofSeconds(8));
        server.stop(0);
        assertThatThrownBy(()->client().distribution(List.of(0L,1_000_000_000L),1_000_000_000L)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(503));
    }
    @Test void chatbotDiagnosticsPreserveStatusMappingAndExcludePayload(org.springframework.boot.test.system.CapturedOutput output) {
        String requestId=UUID.randomUUID().toString();
        server.createContext("/internal/v1/chatbot/interpret",exchange->{
            exchange.getRequestBody().readAllBytes();
            int status=mode.get().equals("invalid-json")?200:Integer.parseInt(mode.get());
            byte[] body="private-backend-detail".getBytes();
            exchange.sendResponseHeaders(status,body.length);exchange.getResponseBody().write(body);exchange.close();
        });
        for(int status:List.of(503,504)){
            mode.set(Integer.toString(status));
            assertThatThrownBy(()->client().interpret(Map.of("requestId",requestId,"messages",List.of("private-question"))))
                .isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(502));
            assertThat(output).contains("request_id="+requestId,"internal_status="+status,"elapsed_ms=","error_type=INTERNAL_HTTP");
        }
        mode.set("invalid-json");
        assertThatThrownBy(()->client().interpret(Map.of("requestId",requestId)))
            .isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(502));
        assertThat(output).contains("internal_status=200","error_type=RESPONSE_PARSE")
            .doesNotContain(key,"private-question","private-backend-detail");
    }

}
