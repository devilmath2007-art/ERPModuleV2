package jin.boot.erp.emp3;

import java.math.*;
import java.util.*;

/** Decimal-only, allowlisted research formulas; raw and provisional values are separate. */
public final class Emp3Calculator {
    public static final MathContext MC=new MathContext(34,RoundingMode.HALF_EVEN);
    static final BigDecimal ZERO=BigDecimal.ZERO, H=new BigDecimal("100");
    public record Settings(BigDecimal cap,BigDecimal floor,BigDecimal alpha,BigDecimal minActual,
            BigDecimal defaultScore,boolean allowEstimated,int scale,BigDecimal tolerance,List<BigDecimal> ordinalPoints) {
        public Settings(BigDecimal cap,BigDecimal floor,BigDecimal alpha,BigDecimal minActual,BigDecimal defaultScore,boolean allowEstimated,int scale,BigDecimal tolerance){this(cap,floor,alpha,minActual,defaultScore,allowEstimated,scale,tolerance,List.of(ZERO,new BigDecimal("25"),new BigDecimal("50"),new BigDecimal("75"),H));}
        public Settings {if(cap==null||floor==null||alpha==null||minActual==null||defaultScore==null||tolerance==null||floor.signum()<0||cap.compareTo(floor)<0||cap.compareTo(new BigDecimal("10000"))>0||alpha.signum()<0||minActual.signum()<0||minActual.compareTo(BigDecimal.ONE)>0||defaultScore.compareTo(floor)<0||defaultScore.compareTo(cap)>0||scale<0||scale>8||tolerance.signum()<=0||ordinalPoints==null||ordinalPoints.size()!=5)throw new IllegalArgumentException("Invalid research settings");ordinalPoints=List.copyOf(ordinalPoints);for(int i=0;i<ordinalPoints.size();i++)if(ordinalPoints.get(i).compareTo(floor)<0||ordinalPoints.get(i).compareTo(cap)>0||i>0&&ordinalPoints.get(i).compareTo(ordinalPoints.get(i-1))<0)throw new IllegalArgumentException("Ordinal rubric bounds/order");}
    }
    public record Item(String metric,String kind,String state,BigDecimal actual,BigDecimal target,BigDecimal previous,
            BigDecimal weight,String policy,BigDecimal defaultScore,BigDecimal smoothingC,BigDecimal floor,BigDecimal cap) {}
    public record Metric(String status,BigDecimal raw,BigDecimal clipped,BigDecimal score) {}
    public record Result(String status,BigDecimal score,BigDecimal provisionalScore,BigDecimal actualShare,BigDecimal defaultShare,
            BigDecimal estimatedShare,BigDecimal missingShare,boolean defaultUsed,List<Map<String,Object>> trace) {}
    static BigDecimal divide(BigDecimal a,BigDecimal b){return a.divide(b,MC);}
    static BigDecimal mul(BigDecimal a,BigDecimal b){return a.multiply(b,MC);}
    static BigDecimal add(BigDecimal a,BigDecimal b){return a.add(b,MC);}
    static BigDecimal value(BigDecimal n){if(n==null||n.abs().compareTo(new BigDecimal("1e18"))>0)throw new IllegalArgumentException("Numeric domain");return n;}
    public static Metric metric(String kind,BigDecimal a,BigDecimal t,BigDecimal previous,BigDecimal c,BigDecimal floor,BigDecimal cap,Settings cfg){
        value(a);if(t!=null)value(t);if(previous!=null)value(previous);value(c);if(c.signum()<0)throw new IllegalArgumentException("Negative smoothing");
        if(c.signum()!=0&&!Set.of("INCREASE","DECREASE").contains(kind))throw new IllegalArgumentException("Unsupported smoothing");
        BigDecimal raw=null;String status="OK";
        switch(kind){
            case "INCREASE","DECREASE" -> {if(t==null||a.signum()<0||t.signum()<0)status="INVALID_RATIO_DOMAIN";else if(t.signum()==0)status="NO_TARGET";
                else if(kind.equals("INCREASE"))raw=divide(mul(H,add(a,c)),add(t,c));else if(add(a,c).signum()==0)status="ZERO_DENOMINATOR";else raw=divide(mul(H,add(t,c)),add(a,c));}
            case "PROXIMITY" -> {if(t==null)throw new IllegalArgumentException("Missing target");raw=mul(H,BigDecimal.ONE.subtract(divide(a.subtract(t,MC).abs(),cfg.tolerance),MC)).max(ZERO);}
            case "THRESHOLD" -> {if(t==null)throw new IllegalArgumentException("Missing target");raw=a.compareTo(t)>=0?H:ZERO;}
            case "STEP" -> {if(a.stripTrailingZeros().scale()>0||a.signum()<0||a.compareTo(new BigDecimal("4"))>0)status="INVALID_STEP";else raw=cfg.ordinalPoints.get(a.intValueExact());}
            case "QUALITATIVE" -> {if(a.stripTrailingZeros().scale()>0||a.compareTo(BigDecimal.ONE)<0||a.compareTo(new BigDecimal("5"))>0)status="INVALID_RUBRIC";else raw=cfg.ordinalPoints.get(a.intValueExact()-1);}
            case "ECONOMIC" -> {if(t==null||t.signum()<=0)status="MISSING_OR_ZERO_COST";else raw=divide(mul(H,a),t);}
            case "GROWTH" -> {if(previous==null||previous.signum()<=0)status="NO_POSITIVE_BASELINE";else if(t==null||t.signum()<=0)status="NO_GROWTH_TARGET";else raw=divide(mul(divide(mul(H,a.subtract(previous,MC)),previous),H),t);}
            default -> throw new IllegalArgumentException("Unsupported formula");
        }
        BigDecimal clipped=raw==null?null:raw.max(floor).min(cap);return new Metric(status,raw,clipped,clipped==null?null:clipped.setScale(cfg.scale,RoundingMode.HALF_UP));
    }
    public static Result aggregate(List<Item> items,Settings cfg){
        if(items==null||items.size()>1000)throw new IllegalArgumentException("Item limit");
        BigDecimal total=ZERO,actual=ZERO,defaults=ZERO,estimated=ZERO,missing=ZERO,num=ZERO,den=ZERO;boolean required=false,invalid=false;
        var trace=new ArrayList<Map<String,Object>>();
        for(Item i:items){if(Set.of("NOT_APPLICABLE","INACTIVE").contains(i.state))continue;BigDecimal w=value(i.weight);if(w.signum()<0)throw new IllegalArgumentException("Negative weight");if(w.signum()==0)continue;
            total=add(total,w);String category="missing",status="MISSING";BigDecimal point=null;
            if(!Set.of("DEFAULT","EXCLUDE","REQUIRED").contains(i.policy))throw new IllegalArgumentException("Missing policy");
            boolean absent=i.state.equals("MISSING")||(i.state.equals("ESTIMATED")&&(!cfg.allowEstimated||i.policy.equals("REQUIRED")));
            var t=new LinkedHashMap<String,Object>();t.put("metric",i.metric);t.put("weight",w);t.put("state",i.state);t.put("policy",i.policy);
            if(i.kind.equals("ECONOMIC")&&(i.target==null||i.target.signum()<=0)){invalid=true;status="MISSING_OR_ZERO_COST";}
            else if(absent){if(i.policy.equals("DEFAULT")){point=i.defaultScore==null?cfg.defaultScore:i.defaultScore;if(point.compareTo(i.floor==null?cfg.floor:i.floor)<0||point.compareTo(i.cap==null?cfg.cap:i.cap)>0)throw new IllegalArgumentException("Default bounds");category="default";}else if(i.policy.equals("REQUIRED"))required=true;}
            else {if(!Set.of("OBSERVED","OBSERVED_ZERO","ESTIMATED").contains(i.state))throw new IllegalArgumentException("Observation state");
                BigDecimal c=i.smoothingC==null?ZERO:i.smoothingC;if(c.signum()==0&&Set.of("INCREASE","DECREASE").contains(i.kind)&&i.target!=null&&i.target.signum()>0)c=mul(cfg.alpha,i.target);
                Metric m=metric(i.kind,i.actual,i.target,i.previous,c,i.floor==null?cfg.floor:i.floor,i.cap==null?cfg.cap:i.cap,cfg);status=m.status;t.put("raw",m.raw);t.put("clipped",m.clipped);t.put("c",c);
                if(status.equals("OK")){point=m.clipped;category=i.state.equals("ESTIMATED")?"estimated":"actual";}else invalid=true;
            }
            switch(category){case "actual"->actual=add(actual,w);case "default"->defaults=add(defaults,w);case "estimated"->estimated=add(estimated,w);default->missing=add(missing,w);}
            if(point!=null){num=add(num,mul(w,point));den=add(den,w);}t.put("provenance",category);t.put("applied",point);t.put("status",status);trace.add(t);
        }
        if(total.signum()==0)return new Result("NO_ITEMS",null,null,ZERO,ZERO,ZERO,ZERO,false,trace);
        // Compare original sums, not a rounded ratio, at the exact coverage boundary.
        String status=required?"REQUIRED_MISSING":invalid||den.signum()==0||actual.compareTo(mul(total,cfg.minActual))<0?"INSUFFICIENT":"CALCULATED";
        BigDecimal provisional=den.signum()==0?null:divide(num,den).setScale(cfg.scale,RoundingMode.HALF_UP);
        return new Result(status,status.equals("CALCULATED")?provisional:null,provisional,divide(actual,total),divide(defaults,total),divide(estimated,total),divide(missing,total),defaults.signum()>0,trace);
    }
    public static Map<String,Object> economic(BigDecimal value,BigDecimal salary,BigDecimal cost,String basis){
        if(!Set.of("BEFORE_LABOR","AFTER_LABOR").contains(basis))throw new IllegalArgumentException("Value basis");
        var out=new LinkedHashMap<String,Object>();out.put("salaryEfficiency",salary==null||salary.signum()<=0?null:divide(value,salary));out.put("costEfficiency",cost==null||cost.signum()<=0?null:divide(value,cost));out.put("netValue",basis.equals("AFTER_LABOR")?value:cost==null?null:value.subtract(cost));out.put("basis",basis);return out;
    }
}
