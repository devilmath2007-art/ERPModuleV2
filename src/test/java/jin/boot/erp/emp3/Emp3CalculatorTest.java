package jin.boot.erp.emp3;
import java.math.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.*;
import static org.assertj.core.api.Assertions.*;

class Emp3CalculatorTest {
    static final Emp3Calculator.Settings CFG=new Emp3Calculator.Settings(new BigDecimal("120"),BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal(".9"),new BigDecimal("60"),false,2,new BigDecimal("10"));
    static BigDecimal n(JsonNode node,String name){var v=node.path(name);return v.isMissingNode()||v.isNull()||v.asText().isEmpty()?null:new BigDecimal(v.asText());}
    static Emp3Calculator.Item item(JsonNode i){return new Emp3Calculator.Item(i.path("metric").asText(),i.path("kind").asText(),i.path("state").asText(),n(i,"actual"),n(i,"target"),n(i,"previous"),n(i,"weight"),i.path("policy").asText("EXCLUDE"),n(i,"default"),null,null,null);}
    static void same(BigDecimal actual,JsonNode expected,String field,String id){String value=expected.path(field).asText();if(value.isEmpty()||value.equals("null"))assertThat(actual).as(id+":"+field).isNull();else assertThat(actual).as(id+":"+field).isEqualByComparingTo(value);}
    @Test void pythonAll2500AppraisalsAndNineMissingPoliciesNumericallyMatch() throws Exception {
        var vectors=new ObjectMapper().readTree(Files.readString(Path.of("data/emp3/java-parity/aggregate.json")));int count=0;
        for(var v:vectors){var items=new ArrayList<Emp3Calculator.Item>();for(var i:v.path("items"))items.add(item(i));var result=Emp3Calculator.aggregate(items,CFG);var e=v.path("expected");String id=v.path("id").asText();assertThat(result.status()).as(id).isEqualTo(e.path("status").asText());same(result.score(),e,"score",id);
            for(var pair:List.of(Map.entry("actual_share",result.actualShare()),Map.entry("default_share",result.defaultShare()),Map.entry("estimated_share",result.estimatedShare()),Map.entry("missing_share",result.missingShare())))same(pair.getValue(),e,pair.getKey(),id);count++;}
        assertThat(count).isEqualTo(2509);
    }
    @Test void pythonAllowlistedFormulaBoundaryVectorsMatch() throws Exception {
        var vectors=new ObjectMapper().readTree(Files.readString(Path.of("data/emp3/java-parity/formula.json")));
        for(var v:vectors){var r=Emp3Calculator.metric(v.path("kind").asText(),n(v,"actual"),n(v,"target"),n(v,"previous"),n(v,"c"),BigDecimal.ZERO,new BigDecimal("120"),CFG);assertThat(r.status()).isEqualTo(v.path("expected").path("status").asText());same(r.score(),v.path("expected"),"score",v.path("kind").asText());if(r.raw()!=null)assertThat(r.raw().subtract(n(v.path("expected"),"raw")).abs()).isLessThanOrEqualTo(new BigDecimal("1e-28"));}
    }
    @Test void pythonSalaryEfficiencyAndAfterLaborDoNotDoubleSubtract() throws Exception {
        for(var v:new ObjectMapper().readTree(Files.readString(Path.of("data/emp3/java-parity/economic.json")))){var r=Emp3Calculator.economic(n(v,"value"),n(v,"salary"),n(v,"cost"),v.path("basis").asText());same((BigDecimal)r.get("salaryEfficiency"),v.path("expected"),"salary_efficiency","economic");same((BigDecimal)r.get("costEfficiency"),v.path("expected"),"cost_efficiency","economic");same((BigDecimal)r.get("netValue"),v.path("expected"),"net_value","economic");}
    }
    @Test void incompleteDataRetainsExplicitProvisionalScoreAndActualZero() {
        var a=new Emp3Calculator.Item("A","INCREASE","OBSERVED_ZERO",BigDecimal.ZERO,new BigDecimal("100"),null,BigDecimal.ONE,"EXCLUDE",null,null,null,null);
        var b=new Emp3Calculator.Item("B","INCREASE","MISSING",null,new BigDecimal("100"),null,BigDecimal.ONE,"DEFAULT",null,null,null,null);
        var r=Emp3Calculator.aggregate(List.of(a,b),CFG);assertThat(r.status()).isEqualTo("INSUFFICIENT");assertThat(r.score()).isNull();assertThat(r.provisionalScore()).isEqualByComparingTo("30");assertThat(r.defaultUsed()).isTrue();assertThat(r.actualShare()).isEqualByComparingTo(".5");assertThat(r.defaultShare()).isEqualByComparingTo(".5");
    }
    @Test void exactNinetyPercentBoundaryAndConfigurationErrors() {
        var items=new ArrayList<Emp3Calculator.Item>();for(int i=0;i<10;i++)items.add(new Emp3Calculator.Item("A"+i,"INCREASE",i<9?"OBSERVED":"MISSING",i<9?new BigDecimal("80"):null,new BigDecimal("100"),null,BigDecimal.ONE,"EXCLUDE",null,null,null,null));
        assertThat(Emp3Calculator.aggregate(items,CFG).status()).isEqualTo("CALCULATED");
        assertThatThrownBy(()->Emp3Calculator.metric("eval(user)",BigDecimal.ONE,BigDecimal.ONE,null,BigDecimal.ZERO,BigDecimal.ZERO,new BigDecimal("120"),CFG)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void pythonAll480OutcomesAndSignedCentTieAllocationsExactlyMatch() throws Exception {
        int count=0;for(var v:new ObjectMapper().readTree(Files.readString(Path.of("data/emp3/java-parity/contribution.json")))){var shares=new ArrayList<Emp3Contribution.Share>();for(var s:v.path("shares"))shares.add(new Emp3Contribution.Share(s.path("ID").asText(),s.path("EMPLOYEE_ID").asText(),s.path("KIND").asText(),n(s,"SHARE")));var allocated=Emp3Contribution.apportion(v.path("id").asText(),n(v,"amount"),shares);for(var s:shares)assertThat(allocated.get(s.id())).isEqualByComparingTo(v.path("expected").path(s.id()).asText());assertThat(allocated.values().stream().reduce(BigDecimal.ZERO,BigDecimal::add)).isEqualByComparingTo(n(v,"amount"));count++;}assertThat(count).isEqualTo(482);
    }
    @Test void configurationHashDoesNotDependOnMapIterationOrder(){var service=new Emp3EvaluationService(null,new ObjectMapper());var a=new LinkedHashMap<String,Object>();a.put("alpha",0);a.put("weights",Map.of("A",1,"B",2));var b=new LinkedHashMap<String,Object>();b.put("weights",Map.of("B",2,"A",1));b.put("alpha",0);assertThat(service.hash(a)).isEqualTo(service.hash(b));}
}
