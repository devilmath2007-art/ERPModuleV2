package jin.boot.erp.analytics;

import java.time.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
public class AnalyticsService {
    private final JdbcTemplate jdbc;private final AnalyticsClient client;
    public AnalyticsService(JdbcTemplate jdbc,AnalyticsClient client){this.jdbc=jdbc;this.client=client;}
    @Transactional(readOnly=true)
    public Map<String,Object> distribution(LocalDate start,LocalDate end,long width){
        jin.boot.erp.service.Emp2Service.validateRange(start,end);
        if(width<1||width>1_000_000_000L||(1_000_000_000L+width-1)/width>100)throw new ResponseStatusException(BAD_REQUEST,"구간 너비는 10,000,000~1,000,000,000 정수로 입력하세요.");
        client.requireEnabled();
        // Same Oracle snapshot for counts and bounded points; never load names or account data.
        jdbc.execute("SET TRANSACTION READ ONLY");
        var args=new ArrayList<Object>();StringBuilder where=new StringBuilder(" WHERE 1=1");
        if(start!=null){where.append(" AND SCORE_DATE >= ?");args.add(Timestamp.valueOf(start.atStartOfDay()));}
        if(end!=null){where.append(" AND SCORE_DATE <= ?");args.add(Timestamp.valueOf(end.atTime(LocalTime.MAX)));}
        var counts=jdbc.queryForMap("SELECT COUNT(*) TOTAL,COUNT(POINT) VALID FROM EMP2"+where,args.toArray());
        long total=((Number)counts.get("TOTAL")).longValue(), valid=((Number)counts.get("VALID")).longValue();
        if(valid>10000)throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"분석은 최대 10,000개의 점수를 지원합니다. 기간을 줄이세요.");
        var points=jdbc.queryForList("SELECT POINT FROM EMP2"+where+" AND POINT IS NOT NULL ORDER BY NO FETCH FIRST 10001 ROWS ONLY",Long.class,args.toArray());
        if(points.size()>10000||points.size()!=valid||points.stream().anyMatch(v->v<0||v>1_000_000_000L))throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"분석 가능한 점수 범위 또는 건수를 확인하세요.");
        var distribution=client.distribution(points,width);
        Map<String,Object> response=new LinkedHashMap<>();response.put("distribution",distribution);response.put("recordCount",total);response.put("excludedCount",total-valid);
        response.put("start",start);response.put("end",end);return response;
    }
}
