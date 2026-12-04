package jin.boot.erp;

import jin.boot.erp.entity.Dept;
import jin.boot.erp.repository.DeptRepository;
import jin.boot.erp.service.DeptService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeptServiceTest {
    DeptRepository repository = mock(DeptRepository.class);
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    DeptService service = new DeptService(repository, jdbc);

    Dept input() {
        Dept d = new Dept(); d.setDeptno(99); d.setDname("TEST"); d.setLoc("SEOUL"); return d;
    }

    @Test void validCreateAndUpdateUseValidatedValues() {
        Dept d = input(); service.create(d); verify(repository).saveAndFlush(d);
        Dept existing = input(); when(repository.findById(99)).thenReturn(Optional.of(existing));
        d.setDname("UPDATED"); service.update(99, d);
        assertThat(existing.getDname()).isEqualTo("UPDATED");
    }

    @Test void rejectsDuplicatesRangesBlankAndByteOverflowBeforeWriting() {
        Dept d = input(); when(repository.existsById(99)).thenReturn(true);
        assertThatThrownBy(() -> service.create(d)).hasMessageContaining("이미");
        d.setDeptno(100); assertThatThrownBy(() -> service.create(d)).hasMessageContaining("1~99");
        d.setDeptno(null); assertThatThrownBy(() -> service.create(d)).isInstanceOf(IllegalArgumentException.class);
        d.setDeptno(1); d.setDname(" "); assertThatThrownBy(() -> service.create(d)).hasMessageContaining("입력");
        d.setDname("가나다라마"); assertThatThrownBy(() -> service.create(d)).hasMessageContaining("14바이트");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test void rejectsMissingTargetsAndChangedId() {
        assertThatThrownBy(() -> service.update(99, input())).hasMessageContaining("없습니다");
        assertThatThrownBy(() -> service.update(98, input())).hasMessageContaining("변경할 수");
        assertThatThrownBy(() -> service.delete(99)).hasMessageContaining("없습니다");
        verify(repository, never()).delete(any());
    }

    @Test void blocksDepartmentWithEmployeesAndDeletesOnlyEmptyDepartment() {
        Dept d = input(); when(repository.findById(99)).thenReturn(Optional.of(d));
        when(jdbc.queryForObject("SELECT COUNT(*) FROM EMP WHERE DEPTNO = ?", Long.class, 99)).thenReturn(1L);
        assertThatThrownBy(() -> service.delete(99)).hasMessageContaining("소속 사원");
        verify(repository, never()).delete(any());
        when(jdbc.queryForObject("SELECT COUNT(*) FROM EMP WHERE DEPTNO = ?", Long.class, 99)).thenReturn(0L);
        service.delete(99); verify(repository).delete(d); verify(repository).flush();
    }

    @Test void createChecksAgainWhenNumberBecomesDuplicateAfterReadOnlyCheck() {
        when(repository.findById(99)).thenReturn(Optional.empty());
        assertThat(service.findById(99)).isEmpty();
        when(repository.existsById(99)).thenReturn(true);
        assertThatThrownBy(() -> service.create(input())).hasMessageContaining("이미");
        verify(repository,never()).saveAndFlush(any());
    }
}
