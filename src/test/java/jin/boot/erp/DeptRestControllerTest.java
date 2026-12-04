package jin.boot.erp;

import jin.boot.erp.controller.DeptRestController;
import jin.boot.erp.entity.Dept;
import jin.boot.erp.service.DeptService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DeptRestControllerTest {
    DeptService service = mock(DeptService.class);
    MockMvc mvc = MockMvcBuilders.standaloneSetup(new DeptRestController(service)).build();
    String valid = "{\"deptno\":99,\"dname\":\"TEST\",\"loc\":\"SEOUL\"}";

    @Test void createsUpdatesAndDeletesUsingOnlyMockService() throws Exception {
        mvc.perform(post("/api/dept/insert").contentType("application/json").content(valid)).andExpect(status().isCreated());
        verify(service).create(argThat(d -> d.getDeptno() == 99 && d.getDname().equals("TEST")));
        when(service.findById(99)).thenReturn(Optional.of(new Dept()));
        mvc.perform(put("/api/dept/update/99").contentType("application/json").content(valid)).andExpect(status().isOk());
        verify(service).update(eq(99), any());
        mvc.perform(delete("/api/dept/delete/99")).andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(service).delete(99);
    }

    @Test void rejectsMissingDuplicateAndEmployeeConstraint() throws Exception {
        mvc.perform(put("/api/dept/update/99").contentType("application/json").content(valid)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/dept/delete/99")).andExpect(status().isNotFound());
        when(service.findById(99)).thenReturn(Optional.of(new Dept()));
        mvc.perform(post("/api/dept/insert").contentType("application/json").content(valid)).andExpect(status().isConflict());
        doThrow(new IllegalArgumentException("소속 사원이 있는 부서는 삭제할 수 없습니다.")).when(service).delete(99);
        mvc.perform(delete("/api/dept/delete/99")).andExpect(status().isConflict());
        doThrow(new DataIntegrityViolationException("mock FK")).when(service).delete(99);
        mvc.perform(delete("/api/dept/delete/99")).andExpect(status().isConflict());
        verify(service, never()).create(any());
        verify(service, never()).update(any(), any());
    }

    @Test void rejectsInvalidInputWithoutWriting() throws Exception {
        for (String body : new String[]{"{}", valid.replace("99", "100"), valid.replace("TEST", ""),
                valid.replace("TEST", "가나다라마"), valid.replace("SEOUL", "가나다라마"), "{bad"}) {
            mvc.perform(post("/api/dept/insert").contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
        mvc.perform(put("/api/dept/update/98").contentType("application/json").content(valid)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/dept/select/abc")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test void handlesServiceValidationAndConcurrentChanges() throws Exception {
        doThrow(new IllegalArgumentException("이미 사용 중인 부서 번호입니다.")).when(service).create(any());
        mvc.perform(post("/api/dept/insert").contentType("application/json").content(valid)).andExpect(status().isConflict());
        doThrow(new IllegalArgumentException("지역을(를) 입력하세요.")).when(service).create(any());
        mvc.perform(post("/api/dept/insert").contentType("application/json").content(valid)).andExpect(status().isBadRequest());
        when(service.findById(99)).thenReturn(Optional.of(new Dept()));
        doThrow(new IllegalArgumentException("수정할 부서가 없습니다.")).when(service).update(eq(99), any());
        mvc.perform(put("/api/dept/update/99").contentType("application/json").content(valid)).andExpect(status().isNotFound());
    }
}
