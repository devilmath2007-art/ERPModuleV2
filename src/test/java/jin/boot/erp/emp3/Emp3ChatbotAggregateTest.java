package jin.boot.erp.emp3;

import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static jin.boot.erp.emp3.Emp3ChatbotAggregate.*;

class Emp3ChatbotAggregateTest {
    Map<String,Object> row(String id, String amount) {
        var result = new HashMap<String,Object>();
        result.put("id",id); result.put("name",id); result.put("average",amount);
        return result;
    }
    final List<Map<String,Object>> authorized = List.of(
            row("D1","79884957.43"),row("D2","53633983.87"),
            row("D3","58369637.23"),row("D4",null));

    @Test void rankingAndMissingValues() {
        assertThat(salaryRows(authorized,Operation.MAX,0,null,null,null))
                .extracting(r->r.get("id")).containsExactly("D1");
        assertThat(salaryRows(authorized,Operation.MIN,0,null,null,null))
                .extracting(r->r.get("id")).containsExactly("D2");
        assertThat(salaryRows(authorized,Operation.TOP_N,2,null,null,null))
                .extracting(r->r.get("id")).containsExactly("D1","D3");
        assertThat(salaryRows(authorized,Operation.BOTTOM_N,2,null,null,null))
                .extracting(r->r.get("id")).containsExactly("D2","D3");
    }

    @Test void salaryThresholdAndDifference() {
        assertThat(salaryRows(authorized,Operation.AT_LEAST,0,null,null,new BigDecimal("60000000")))
                .extracting(r->r.get("id")).containsExactly("D1");
        assertThat(salaryRows(authorized,Operation.DIFFERENCE,0,"D1","D2",null))
                .singleElement().satisfies(r->assertThat(r.get("difference")).isEqualTo("26250973.56"));
    }

    @Test void unauthorizedAndInvalidRowsFailClosed() {
        assertThatThrownBy(()->salaryRows(authorized,Operation.DIFFERENCE,0,"D1","HIDDEN",null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->salaryRows(authorized,Operation.TOP_N,0,null,null,null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->salaryRows(List.of(row("D1","1"),row("D1","2")),Operation.MAX,0,null,null,null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->salaryRows(List.of(row("D1","-1")),Operation.MAX,0,null,null,null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void directHeadcountRankingDoesNotUseDescendants() {
        var rows = List.<Map<String,Object>>of(
                Map.of("id","D1","name","부서1","headcount",4L),
                Map.of("id","D2","name","부서2","headcount",12L),
                Map.of("id","D3","name","부서3","headcount",0L));
        assertThat(headcountRows(rows,Operation.MAX,0)).extracting(r->r.get("id")).containsExactly("D2");
        assertThat(headcountRows(rows,Operation.MIN,0)).extracting(r->r.get("id")).containsExactly("D3");
        assertThat(headcountRows(rows,Operation.TOP_N,2)).extracting(r->r.get("id")).containsExactly("D2","D1");
        assertThatThrownBy(()->headcountRows(rows,Operation.DIFFERENCE,0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->headcountRows(List.of(Map.of("id","D1","name","부서1","headcount",-1)),Operation.MAX,0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void sourceIsNeverMutated() {
        var before = authorized.toString();
        salaryRows(authorized,Operation.TOP_N,2,null,null,null);
        assertThat(authorized.toString()).isEqualTo(before);
    }
}
