package jin.boot.erp;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;
import jin.boot.erp.service.Emp2Service;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Emp2ServiceTest {
    Emp2Repository scores = mock(Emp2Repository.class);
    Emp2Service service = new Emp2Service(scores);
    Emp2 input() {
        Emp2 e = new Emp2(); e.setName("테스트"); e.setPoint(0L); e.setScoreDate(LocalDateTime.of(2026,10,30,12,0)); return e;
    }
    @Test void createsWithGeneratedIdAndBothScoreBoundaries() {
        when(scores.saveAndFlush(any())).thenAnswer(call -> { Emp2 e=call.getArgument(0); e.setNo(1L); return e; });
        assertThat(service.create(input())).isEqualTo(1L);
        Emp2 max=input(); max.setPoint(1_000_000_000L); assertThat(service.create(max)).isEqualTo(1L);
    }
    @Test void rejectsIdAndInvalidOrMissingFieldsBeforeSaving() {
        Emp2 e=input(); e.setNo(1L); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("자동 생성");
        e.setNo(null); e.setName(" "); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("이름");
        e.setName("가".repeat(17)); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("50바이트");
        e.setName("TEST"); e.setPoint(-1L); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("점수");
        e.setPoint(1_000_000_001L); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("점수");
        e.setPoint(null); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("점수");
        e.setPoint(0L); e.setScoreDate(LocalDateTime.of(10000,1,1,0,0)); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("일시");
        verify(scores, never()).saveAndFlush(any());
    }
    @Test void missingDateIsGeneratedForCreateAndPreservedForUpdate() {
        when(scores.saveAndFlush(any())).thenAnswer(call->{Emp2 e=call.getArgument(0);e.setNo(42L);return e;});
        Emp2 created=input();created.setScoreDate(null);
        LocalDateTime before=LocalDateTime.now().withNano(0);
        service.create(created);
        assertThat(created.getScoreDate()).isBetween(before,LocalDateTime.now().withNano(0));
        Emp2 existing=input();existing.setNo(42L);existing.setScoreDate(LocalDateTime.of(2026,10,30,14,25,37));
        when(scores.findById(42L)).thenReturn(Optional.of(existing));
        Emp2 edit=input();edit.setScoreDate(null);service.update(42L,edit);
        assertThat(existing.getScoreDate()).isEqualTo(LocalDateTime.of(2026,10,30,14,25,37));
    }
    @Test void updatesAndDeletesExistingScore() {
        Emp2 existing=input(); existing.setNo(1L); when(scores.findById(1L)).thenReturn(Optional.of(existing));
        Emp2 changed=input(); changed.setPoint(123L); service.update(1L,changed);
        assertThat(existing.getPoint()).isEqualTo(123L); verify(scores).saveAndFlush(existing);
        service.delete(1L); verify(scores).delete(existing); verify(scores).flush();
    }
    @Test void missingOrChangedIdNeverWrites() {
        assertThatThrownBy(() -> service.update(1L,input())).hasMessageContaining("없습니다");
        assertThatThrownBy(() -> service.delete(1L)).hasMessageContaining("없습니다");
        Emp2 changed=input(); changed.setNo(2L);
        assertThatThrownBy(() -> service.update(1L,changed)).hasMessageContaining("변경");
        verify(scores, never()).saveAndFlush(any()); verify(scores, never()).delete(any());
    }
}
