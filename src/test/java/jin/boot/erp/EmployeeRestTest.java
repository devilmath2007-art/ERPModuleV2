package jin.boot.erp;

import jin.boot.erp.controller.*;
import jin.boot.erp.entity.*;
import jin.boot.erp.repository.*;
import jin.boot.erp.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmployeeRestTest {
    EmpRepository employees = mock(EmpRepository.class);
    DeptRepository departments = mock(DeptRepository.class);
    MockMvc mvc = MockMvcBuilders.standaloneSetup(new EmpRestController(new EmpService(employees,departments)))
            .setControllerAdvice(new ManagementRestErrors()).build();
    String body = "{\"empno\":9999,\"ename\":\"TEST\",\"deptno\":10}";
    @Test void crudAndDuplicateCheckUseMockRepositories() throws Exception {
        when(departments.findById(10)).thenReturn(Optional.of(new Dept()));
        mvc.perform(post("/api/emp/insert").contentType("application/json").content(body)).andExpect(status().isCreated());
        verify(employees).saveAndFlush(any());
        Emp existing=new Emp(); existing.setEmpno(9999);
        when(employees.findById(9999)).thenReturn(Optional.of(existing));
        mvc.perform(get("/api/emp/check").param("empno","9999")).andExpect(content().string("{\"exists\":true}"));
        mvc.perform(put("/api/emp/update/9999").contentType("application/json").content(body)).andExpect(status().isOk());
        mvc.perform(delete("/api/emp/delete/9999")).andExpect(status().isNoContent());
        verify(employees).delete(existing);
    }
    @Test void validatesRequiredBytesMoneyDatesAndDepartmentBeforeSave() throws Exception {
        for(String value: new String[]{"{}",body.replace("TEST","가나다라"),body.replace("9999","10000"),
                body.replace("10}","100}"),body.replace("10}","10,\"sal\":-1}"),
                body.replace("10}","10,\"comm\":1.001}"),body.replace("10}","10,\"hiredate\":\"2026-02-30T12:00:00\"}")}) {
            mvc.perform(post("/api/emp/insert").contentType("application/json").content(value)).andExpect(status().isBadRequest());
        }
        verify(employees,never()).saveAndFlush(any());
    }
    @Test void duplicateAndMissingAreMeaningfulStatuses() throws Exception {
        when(departments.findById(10)).thenReturn(Optional.of(new Dept()));
        when(employees.existsById(9999)).thenReturn(true);
        mvc.perform(post("/api/emp/insert").contentType("application/json").content(body)).andExpect(status().isConflict());
        mvc.perform(get("/api/emp/select/9999")).andExpect(status().isNotFound());
        mvc.perform(delete("/api/emp/delete/9999")).andExpect(status().isNotFound());
        verify(employees,never()).delete(any());
    }
}
