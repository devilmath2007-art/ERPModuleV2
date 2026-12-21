package jin.boot.erp.emp3;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
class Emp3TieVerificationTest {
    @Test void allFiveHeadcountMinimumTiesAreReturned() {
        var rows = new ArrayList<Map<String,Object>>();
        for (int i=1;i<=5;i++) rows.add(Map.of("id","D"+i,"name","부서"+i,"headcount",1L));
        rows.add(Map.of("id","D6","name","회계재무","headcount",6L));
        var result=Emp3ChatbotAggregate.headcountRows(rows,Emp3ChatbotAggregate.Operation.MIN,0);
        assertThat(result).hasSize(5);
        assertThat(result).allSatisfy(row -> assertThat(row.get("headcount")).isEqualTo(1L));
    }
    @Test void allSalaryMaximumTiesAreReturned() {
        var rows=List.<Map<String,Object>>of(
            Map.of("id","D1","name","A","average","79884957.43"),
            Map.of("id","D2","name","B","average","79884957.43"),
            Map.of("id","D3","name","C","average","53633983.87"));
        var result=Emp3ChatbotAggregate.salaryRows(rows,Emp3ChatbotAggregate.Operation.MAX,0,null,null,null);
        assertThat(result).hasSize(2);
    }
}