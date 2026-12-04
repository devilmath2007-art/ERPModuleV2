package jin.boot.erp;

import jin.boot.erp.controller.*;
import jin.boot.erp.entity.*;
import jin.boot.erp.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.nio.charset.StandardCharsets;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.*;
import java.util.Optional;

class WriteRequestTest {
    DeptService departments=mock(DeptService.class);
    EmpService employees=mock(EmpService.class);
    Emp2Service scores=mock(Emp2Service.class);
    MockMvc mvc=MockMvcBuilders.standaloneSetup(new DeptController(departments),new EmpController(employees,departments),new Emp2Controller(scores)).build();

    @Test void departmentWriteRequestsUsePostAndRejectMalformedNumber() throws Exception {
        mvc.perform(post("/dept").param("deptno","99").param("dname","TEST").param("loc","SEOUL"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/dept/99"));
        verify(departments).create(any(Dept.class)); clearInvocations(departments);
        mvc.perform(post("/dept").param("deptno","bad")).andExpect(view().name("dept/form"));
        verify(departments,never()).create(any());
        mvc.perform(post("/dept/99").param("deptno","99").param("dname","TEST").param("loc","SEOUL"))
                .andExpect(redirectedUrl("/dept/99")); verify(departments).update(eq(99),any());
        mvc.perform(post("/dept/99/delete")).andExpect(redirectedUrl("/dept")); verify(departments).delete(99);
        mvc.perform(get("/dept/99/delete")).andExpect(status().isMethodNotAllowed());
    }

    @Test void departmentDuplicateCheckIsReadOnlyAndRejectsInvalidKeys() throws Exception {
        when(departments.findById(10)).thenReturn(Optional.of(new Dept()));
        when(departments.findById(99)).thenReturn(Optional.empty());
        mvc.perform(get("/dept/check").param("deptno","10")).andExpect(status().isOk())
                .andExpect(content().string("{\"exists\":true}"))
                .andExpect(header().string("Cache-Control","no-store"));
        mvc.perform(get("/dept/check").param("deptno","99")).andExpect(status().isOk())
                .andExpect(content().string("{\"exists\":false}"));
        clearInvocations(departments);
        for(String value : new String[]{"0","100","-1","1.5","abc",""}) {
            mvc.perform(get("/dept/check").param("deptno",value)).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/dept/check")).andExpect(status().isBadRequest());
        // The existing POST /dept/{deptno} mapping rejects "check" as a nonnumeric key.
        mvc.perform(post("/dept/check").param("deptno","10")).andExpect(status().isBadRequest());
        verifyNoInteractions(departments);
    }

    @Test void finalCreateStillRejectsDuplicateReportedByService() throws Exception {
        doThrow(new IllegalArgumentException("이미 사용 중인 부서 번호입니다.")).when(departments).create(any());
        mvc.perform(post("/dept").param("deptno","10").param("dname","TEST").param("loc","SEOUL"))
                .andExpect(view().name("dept/form"))
                .andExpect(model().attributeHasFieldErrors("department","deptno"));
    }

    @Test void employeeBindingPreservesOptionalNullsAndRejectsMalformedDates() throws Exception {
        mvc.perform(post("/emp").param("empno","9999").param("ename","TEST").param("deptno","10"))
                .andExpect(redirectedUrl("/emp/9999")); verify(employees).create(argThat(e -> e.getSal()==null && e.getDeptno()==10));
        clearInvocations(employees);
        mvc.perform(post("/emp").param("empno","9999").param("hiredate","2026-02-30T12:00:00"))
                .andExpect(view().name("emp/form")); verify(employees,never()).create(any());
        mvc.perform(post("/emp/9999").param("empno","9999").param("ename","TEST").param("deptno","10"))
                .andExpect(redirectedUrl("/emp/9999")); verify(employees).update(eq(9999),any());
        mvc.perform(post("/emp/9999/delete")).andExpect(redirectedUrl("/emp")); verify(employees).delete(9999);
    }

    @Test void scoreRequestsNeverRequireUserAssignedId() throws Exception {
        when(scores.create(any())).thenReturn(42L);
        mvc.perform(post("/emp2").param("name","TEST").param("point","100").param("scoreDate","2026-10-30T12:00:00"))
                .andExpect(redirectedUrl("/emp2/42")); verify(scores).create(argThat(e -> e.getNo()==null));
        clearInvocations(scores);
        mvc.perform(post("/emp2").param("point","1.5")).andExpect(view().name("emp2/form")); verify(scores,never()).create(any());
        mvc.perform(post("/emp2/42").param("name","TEST").param("point","0").param("scoreDate","2026-10-30T12:00:00"))
                .andExpect(redirectedUrl("/emp2/42")); verify(scores).update(eq(42L),any());
        mvc.perform(post("/emp2/42/delete")).andExpect(redirectedUrl("/emp2")); verify(scores).delete(42L);
    }

    @Test void csvUploadShowsSuccessAndAllCancelledCounts() throws Exception {
        var file=new MockMultipartFile("file","scores.csv","text/csv","NAME,POINT,SCORE_DATE\nA,1,2026-10-30".getBytes(StandardCharsets.UTF_8));
        when(scores.importCsv(any())).thenReturn(1);
        mvc.perform(multipart("/emp2/upload").file(file)).andExpect(view().name("emp2/upload"))
                .andExpect(model().attribute("successCount",1)).andExpect(model().attribute("failureCount",0));
        when(scores.importCsv(any())).thenThrow(new CsvUploadException(3,java.util.List.of("3행: 점수 오류")));
        mvc.perform(multipart("/emp2/upload").file(file)).andExpect(model().attribute("successCount",0))
                .andExpect(model().attribute("failureCount",3));
    }
}
