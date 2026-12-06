package jin.boot.erp.audit;

import java.time.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {
    private final JdbcTemplate jdbc;
    public AuditController(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @GetMapping
    public Map<String,Object> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="25") int size,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(required=false) AuditEntry.Domain domain,@RequestParam(required=false) AuditEntry.Action action,
            @RequestParam(required=false) AuditEntry.Result result,@RequestParam(required=false) Long actor) {
        if(page<0||page>100000||size<1||size>100||actor!=null&&actor<1||start!=null&&end!=null&&start.isAfter(end)
                ||start!=null&&(start.getYear()<1||start.getYear()>9999)||end!=null&&(end.getYear()<1||end.getYear()>=9999))
            throw new ResponseStatusException(BAD_REQUEST,"감사 조회 조건을 확인하세요.");
        if(domain==AuditEntry.Domain.EMP3)throw new ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"HR audit requires separate authorization");
        StringBuilder where=new StringBuilder(" WHERE DOMAIN<>'EMP3'");List<Object> args=new ArrayList<>();
        if(start!=null){where.append(" AND OCCURRED_AT >= ?");args.add(start.atStartOfDay().atOffset(ZoneOffset.UTC));}
        if(end!=null){where.append(" AND OCCURRED_AT < ?");args.add(end.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));}
        for(var entry:List.of(new AbstractMap.SimpleEntry<>("DOMAIN",domain),new AbstractMap.SimpleEntry<>("ACTION",action),new AbstractMap.SimpleEntry<>("RESULT",result))) {
            if(entry.getValue()!=null){where.append(" AND "+entry.getKey()+" = ?");args.add(entry.getValue().toString());}
        }
        if(actor!=null){where.append(" AND ACTOR_ID = ?");args.add(actor);}
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM ERP_AUDIT_LOG"+where,Long.class,args.toArray());
        args.add((long)page*size);args.add(size);
        var rows=jdbc.query("SELECT ID,OCCURRED_AT,ACTOR_ID,DOMAIN,ACTION,TARGET_ID,RESULT,REASON,REQUEST_ID,SUMMARY FROM ERP_AUDIT_LOG"+where+" ORDER BY OCCURRED_AT DESC,ID DESC OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",(rs,n)->{
            Map<String,Object> row=new LinkedHashMap<>();row.put("id",rs.getLong(1));row.put("occurredAt",rs.getObject(2,OffsetDateTime.class).toString());
            row.put("actorId",rs.getObject(3));row.put("domain",rs.getString(4));row.put("action",rs.getString(5));row.put("targetId",rs.getObject(6));
            row.put("result",rs.getString(7));row.put("reason",rs.getString(8));row.put("requestId",rs.getString(9));row.put("summary",rs.getString(10));return row;
        },args.toArray());
        return Map.of("rows",rows,"total",total==null?0:total,"page",page,"size",size);
    }
}
