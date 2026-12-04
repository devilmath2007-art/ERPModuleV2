package jin.boot.erp;

import jin.boot.erp.entity.*;
import jin.boot.erp.repository.*;
import jin.boot.erp.service.EmpService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmpServiceTest {
    EmpRepository employees = mock(EmpRepository.class);
    DeptRepository departments = mock(DeptRepository.class);
    EmpService service = new EmpService(employees, departments);
    Emp input() {
        Emp e = new Emp(); e.setEmpno(9999); e.setEname("TEST"); e.setDeptno(10);
        Dept d = new Dept(); d.setDeptno(10); when(departments.findById(10)).thenReturn(Optional.of(d));
        return e;
    }

    @Test void createsAndUpdatesOnlyWithValidDepartment() {
        Emp e = input(); service.create(e); verify(employees).saveAndFlush(e);
        assertThat(e.getDepartment().getDeptno()).isEqualTo(10);
        Emp existing = new Emp(); when(employees.findById(9999)).thenReturn(Optional.of(existing));
        e.setEname("EDITED"); service.update(9999,e);
        assertThat(existing.getEname()).isEqualTo("EDITED");
    }

    @Test void rejectsInvalidReferencesDuplicatesAndMissingTargets() {
        Emp e = input(); e.setDeptno(99);
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("존재하지 않는 부서");
        e.setDeptno(10); when(employees.existsById(9999)).thenReturn(true);
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("이미");
        assertThatThrownBy(() -> service.update(9999,e)).hasMessageContaining("없습니다");
        assertThatThrownBy(() -> service.delete(9999)).hasMessageContaining("없습니다");
        verify(employees, never()).saveAndFlush(any());
        verify(employees, never()).delete(any());
    }

    @Test void rejectsInvalidNumbersByteLengthsAndMoney() {
        Emp e = input(); e.setEmpno(10000);
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("1~9999");
        e.setEmpno(1); e.setEname("가나다라");
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("10바이트");
        e.setEname(" "); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("이름");
        e.setEname("TEST"); e.setSal(new BigDecimal("100000"));
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("급여");
        e.setSal(new BigDecimal("0.001")); assertThatThrownBy(() -> service.create(e)).hasMessageContaining("급여");
        e.setSal(null); e.setComm(new BigDecimal("-1"));
        assertThatThrownBy(() -> service.create(e)).hasMessageContaining("수당");
        verify(employees, never()).saveAndFlush(any());
    }

    @Test void deletesExistingEmployee() {
        Emp e = input(); when(employees.findById(9999)).thenReturn(Optional.of(e));
        service.delete(9999); verify(employees).delete(e); verify(employees).flush();
    }
}
