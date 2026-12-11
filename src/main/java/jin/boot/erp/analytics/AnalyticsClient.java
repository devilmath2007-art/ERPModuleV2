package jin.boot.erp.analytics;

import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;
import static org.springframework.http.HttpStatus.*;

@Component
public class AnalyticsClient {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger(AnalyticsClient.class);
    static final int LIMIT=1_048_576;
    private final boolean enabled; private final URI base; private final String key; private final ObjectMapper mapper;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    public AnalyticsClient(@Value("${ERP_ANALYTICS_ENABLED:false}") boolean enabled,
            @Value("${FASTAPI_URL:http://127.0.0.1:8000}") String url,
            @Value("${INTERNAL_API_KEY:}") String key,ObjectMapper mapper) {
        this.enabled=enabled;this.key=key;this.mapper=mapper;
        URI parsed=null;
        if(enabled) {
            try { parsed=URI.create(url);if(!"http".equals(parsed.getScheme())||!Set.of("127.0.0.1","localhost","[::1]").contains(parsed.getHost())
                    ||parsed.getUserInfo()!=null||parsed.getQuery()!=null||parsed.getFragment()!=null||!Set.of("","/").contains(parsed.getPath())
                    ||parsed.getPort()<1||parsed.getPort()>65535||key.length()<32)throw new IllegalArgumentException(); }
            catch(RuntimeException invalid){throw new IllegalStateException("Invalid analytics configuration: check FASTAPI_URL and INTERNAL_API_KEY (values hidden)");}
        }
        base=parsed;
    }
    public void requireEnabled(){if(!enabled)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"분석 서비스가 비활성화되어 있습니다.");}
    public JsonNode distribution(List<Long> points,long width) {
        String id=UUID.randomUUID().toString();
        return exchange("/internal/v1/emp2/distribution",Map.of("requestId",id,"points",points,"bucketWidth",width),
                value->validate(value,id,points.size(),width));
    }
    public JsonNode interpret(Map<String,Object> payload) {
        return exchange("/internal/v1/chatbot/interpret",payload,value->{});
    }
    private JsonNode exchange(String path,Map<String,Object> payload,java.util.function.Consumer<JsonNode> validator) {
        requireEnabled();
        long started=System.nanoTime();int internalStatus=0;String errorType="REQUEST_ENCODING";
        boolean diagnose=path.equals("/internal/v1/chatbot/interpret");
        String requestId=safeId(payload.get("requestId"));
        try {
            byte[] body=mapper.writeValueAsBytes(payload);
            if(body.length>LIMIT)throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"분석 요청 크기를 초과했습니다.");
            errorType="TRANSPORT_ERROR";
            var request=HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(5))
                    .header("Content-Type","application/json").header("X-Internal-Key",key).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build();
            var future=http.sendAsync(request,info->new LimitedBody());
            HttpResponse<byte[]> response;
            try{response=future.get(7,TimeUnit.SECONDS);}catch(TimeoutException timedOut){future.cancel(true);throw timedOut;}
            internalStatus=response.statusCode();errorType="INTERNAL_HTTP";
            if(response.statusCode()==401||response.statusCode()==403)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"분석 서비스 인증을 확인하세요.");
            if(response.statusCode()!=200)throw new ResponseStatusException(BAD_GATEWAY,"분석 서비스 응답을 확인하지 못했습니다.");
            errorType="RESPONSE_PARSE";
            JsonNode value=mapper.readTree(response.body());errorType="RESPONSE_VALIDATION";validator.accept(value);
            if(diagnose)diagnostic(requestId,internalStatus,started,"NONE");
            return value;
        }catch(ResponseStatusException controlled){if(diagnose)diagnostic(requestId,internalStatus,started,errorType);throw controlled;}
        catch(InterruptedException interrupted){if(diagnose)diagnostic(requestId,internalStatus,started,"INTERRUPTED");Thread.currentThread().interrupt();throw new ResponseStatusException(SERVICE_UNAVAILABLE,"분석 요청이 중단되었습니다.");}
        catch(Exception unavailable){
            boolean timedOut=false, disconnected=false;
            for(Throwable cause=unavailable;cause!=null;cause=cause.getCause()){
                timedOut|=cause instanceof TimeoutException||cause instanceof java.net.http.HttpTimeoutException;
                disconnected|=cause instanceof java.net.ConnectException;
            }
            if(diagnose)diagnostic(requestId,internalStatus,started,timedOut?"TIMEOUT":disconnected?"CONNECT_ERROR":errorType);
            if(timedOut)throw new ResponseStatusException(GATEWAY_TIMEOUT,"분석 응답 시간이 초과되었습니다.");
            if(disconnected)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"분석 서비스에 연결할 수 없습니다.");
            throw new ResponseStatusException(BAD_GATEWAY,"분석 서비스 응답을 확인하지 못했습니다.");
        }
    }
    private static String safeId(Object value) {
        try{return UUID.fromString(value instanceof String text?text:"").toString();}
        catch(IllegalArgumentException invalid){return "none";}
    }
    private static void diagnostic(String requestId,int status,long started,String type) {
        String auditId="none";
        if(org.springframework.web.context.request.RequestContextHolder.getRequestAttributes() instanceof org.springframework.web.context.request.ServletRequestAttributes attributes)
            auditId=safeId(attributes.getRequest().getAttribute(jin.boot.erp.audit.AuditTrail.REQUEST_ID));
        long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started);
        // Fixed enums/UUIDs only. Never log payload, headers, body, URL or exceptions.
        if(type.equals("NONE"))LOG.info("i01_internal request_id={} audit_request_id={} internal_status={} elapsed_ms={} error_type={}",requestId,auditId,status,elapsed,type);
        else LOG.warn("i01_internal request_id={} audit_request_id={} internal_status={} elapsed_ms={} error_type={}",requestId,auditId,status,elapsed,type);
    }
    static boolean integer(JsonNode node,long expected){return node!=null&&node.isIntegralNumber()&&node.bigIntegerValue().equals(java.math.BigInteger.valueOf(expected));}
    static void validate(JsonNode value,String id,int count,long width) {
        int size=(int)((1_000_000_000L+width-1)/width);
        if(value==null||!value.isObject()||value.size()!=4||!integer(value.get("apiVersion"),1)||!integer(value.get("validCount"),count)
                ||value.get("requestId")==null||!value.get("requestId").isString()||!value.get("requestId").asText().equals(id)
                ||value.get("buckets")==null||!value.get("buckets").isArray()||value.get("buckets").size()!=size)throw new IllegalArgumentException("Invalid analysis response");
        long sum=0;
        for(int i=0;i<size;i++){
            var b=value.get("buckets").get(i);var n=b.get("count");
            if(!b.isObject()||b.size()!=4||!integer(b.get("lower"),i*width)||!integer(b.get("upper"),Math.min((i+1)*width,1_000_000_000L))
                    ||b.get("upperInclusive")==null||!b.get("upperInclusive").isBoolean()||b.get("upperInclusive").asBoolean()!=(i==size-1)
                    ||n==null||!n.isIntegralNumber()||n.bigIntegerValue().signum()<0||n.bigIntegerValue().compareTo(java.math.BigInteger.valueOf(count))>0)throw new IllegalArgumentException("Invalid analysis bucket");
            sum+=n.longValue();
        }
        if(sum!=count)throw new IllegalArgumentException("Invalid analysis count");
    }
    static class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        final CompletableFuture<byte[]> result=new CompletableFuture<>();final ByteArrayOutputStream bytes=new ByteArrayOutputStream();Flow.Subscription subscription;
        @Override public CompletionStage<byte[]> getBody(){return result;}
        @Override public void onSubscribe(Flow.Subscription subscription){this.subscription=subscription;subscription.request(1);}
        @Override public void onNext(List<ByteBuffer> buffers){
            for(var buffer:buffers){if(bytes.size()+buffer.remaining()>LIMIT){subscription.cancel();result.completeExceptionally(new IOException("Analysis response too large"));return;}byte[] part=new byte[buffer.remaining()];buffer.get(part);bytes.writeBytes(part);}
            subscription.request(1);
        }
        @Override public void onError(Throwable error){result.completeExceptionally(error);}
        @Override public void onComplete(){result.complete(bytes.toByteArray());}
    }
}
