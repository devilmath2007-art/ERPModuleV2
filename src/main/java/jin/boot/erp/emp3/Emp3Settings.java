package jin.boot.erp.emp3;
import java.math.BigDecimal;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
@Component
public class Emp3Settings {
    private final Environment env;
    public Emp3Settings(Environment env){this.env=env;}
    public Emp3Calculator.Settings current(){return new Emp3Calculator.Settings(n("cap","120"),n("floor","0"),n("alpha","0"),n("min-actual",".9"),n("default-score","60"),env.getProperty("erp.emp3.allow-estimated",Boolean.class,false),env.getProperty("erp.emp3.scale",Integer.class,2),n("tolerance","10"),java.util.Arrays.stream(env.getProperty("erp.emp3.ordinal-points","0,25,50,75,100").split(",")).map(String::trim).map(BigDecimal::new).toList());}
    private BigDecimal n(String key,String fallback){return new BigDecimal(env.getProperty("erp.emp3."+key,fallback));}
}
