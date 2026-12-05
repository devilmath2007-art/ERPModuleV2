package jin.boot.erp;

import jin.boot.erp.audit.*;
import jin.boot.erp.entity.*;
import jin.boot.erp.repository.*;
import jin.boot.erp.service.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import static jin.boot.erp.audit.AuditEntry.*;

class AuditHooksTest {
    @Test void departmentWritesEmitOnlyAfterRepositorySuccess() {
        var repo=mock(DeptRepository.class);var service=new DeptService(repo,mock(org.springframework.jdbc.core.JdbcTemplate.class));var audit=mock(AuditTrail.class);
        ReflectionTestUtils.setField(service,"audit",audit);
        var dept=new Dept();dept.setDeptno(99);dept.setDname("TEST");dept.setLoc("TEST");
        service.create(dept);verify(audit).success(Domain.DEPT,Action.CREATE,99L);
        clearInvocations(audit);doThrow(new org.springframework.dao.DataIntegrityViolationException("mock")).when(repo).saveAndFlush(any());
        assertThatThrownBy(()->service.create(dept)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);verifyNoInteractions(audit);
    }
    @Test void csvIsOneBatchEventAndInvalidBatchHasNoSuccessEvent() throws Exception {
        var service=new Emp2Service(mock(Emp2Repository.class));var audit=mock(AuditTrail.class);ReflectionTestUtils.setField(service,"audit",audit);
        service.importCsv(new ByteArrayInputStream("NAME,POINT,SCORE_DATE\nA,1,2026-12-05\nB,2,2026-12-05".getBytes(StandardCharsets.UTF_8)));
        verify(audit).success(Domain.EMP2,Action.CSV_IMPORT,null,2L);verifyNoMoreInteractions(audit);
        clearInvocations(audit);
        assertThatThrownBy(()->service.importCsv(new ByteArrayInputStream("invalid".getBytes(StandardCharsets.UTF_8)))).isInstanceOf(CsvUploadException.class);verifyNoInteractions(audit);
    }
}
