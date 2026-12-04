package jin.boot.erp;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;
import jin.boot.erp.service.Emp2Service;
import java.util.List;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Emp2StatisticsTest {
    Emp2Repository scores = mock(Emp2Repository.class);
    Emp2Service service = new Emp2Service(scores);
    Emp2 row(String name, Long point) { Emp2 e = new Emp2(); e.setName(name); e.setPoint(point); return e; }

    @Test void emptyDataHasZeroSumAndNoAverage() {
        when(scores.findAllByOrderByNoAsc()).thenReturn(List.of());
        var stats = service.statistics();
        assertThat(stats.total()).isZero(); assertThat(stats.average()).isNull(); assertThat(stats.people()).isEmpty();
    }

    @Test void groupsByExactNameSupportsLargeTotalsAndIgnoresNullPointsInAverage() {
        when(scores.findAllByOrderByNoAsc()).thenReturn(List.of(row("A",1_000_000_000L),row("A",1_000_000_000L),row("A",1_000_000_000L),row("A",null),row("B",0L),row(null,null)));
        var stats = service.statistics();
        assertThat(stats.total()).isEqualByComparingTo("3000000000");
        assertThat(stats.average()).isEqualByComparingTo("750000000");
        assertThat(stats.people()).hasSize(3);
        var a=stats.people().getFirst(); assertThat(a.recordCount()).isEqualTo(4); assertThat(a.pointCount()).isEqualTo(3);
        assertThat(a.average()).isEqualByComparingTo("1000000000");
        assertThat(stats.people().get(2).average()).isNull();
    }

    @Test void dateRangeIncludesBothDaysAndRejectsReversedRange() {
        Emp2 first=row("A",10L); first.setScoreDate(LocalDate.of(2026,10,1).atStartOfDay());
        Emp2 last=row("A",20L); last.setScoreDate(LocalDate.of(2026,10,31).atTime(23,59,59));
        Emp2 outside=row("A",100L); outside.setScoreDate(LocalDate.of(2026,11,1).atStartOfDay());
        when(scores.findAllByOrderByNoAsc()).thenReturn(List.of(first,last,outside,row("B",5L)));
        assertThat(service.findAll(LocalDate.of(2026,10,1),LocalDate.of(2026,10,31))).containsExactly(first,last);
        assertThat(service.statistics(LocalDate.of(2026,10,1),LocalDate.of(2026,10,31),"sum",null).total()).isEqualByComparingTo("30");
        assertThatThrownBy(() -> service.findAll(LocalDate.of(2026,11,1),LocalDate.of(2026,10,1))).hasMessageContaining("시작일");
    }

    @Test void belowThresholdIsStrictAndAverageComparisonDoesNotRound() {
        when(scores.findAllByOrderByNoAsc()).thenReturn(List.of(row("A",100L),row("A",100L),row("A",0L),row("B",200L),row("C",null)));
        assertThat(service.statistics(null,null,"sum",new BigDecimal("200")).people()).extracting(p->p.name()).containsExactly("C");
        assertThat(service.statistics(null,null,"average",new BigDecimal("66.67")).people()).extracting(p->p.name()).containsExactly("A");
        assertThatThrownBy(() -> service.statistics(null,null,"sum",new BigDecimal("-1"))).hasMessageContaining("0 이상");
        assertThatThrownBy(() -> service.statistics(null,null,"bad",null)).hasMessageContaining("기준");
    }
}
