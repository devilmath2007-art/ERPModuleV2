package jin.boot.erp;

import jin.boot.erp.controller.*;
import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;
import jin.boot.erp.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ScoreRestTest {
    Emp2Repository repository=mock(Emp2Repository.class);
    MockMvc mvc=MockMvcBuilders.standaloneSetup(new Emp2RestController(new Emp2Service(repository)))
            .setControllerAdvice(new ManagementRestErrors()).build();
    String body="{\"name\":\"A\",\"point\":100,\"scoreDate\":\"2026-11-04T12:00:00\"}";
    @Test void csvManualTimeOverridesAllFileDatesAndDropsOnlyNewSeconds() throws Exception {
        when(repository.saveAndFlush(any())).thenAnswer(call->call.getArgument(0));
        var file=new MockMultipartFile("file","scores.csv","text/csv",
                "NAME,POINT,SCORE_DATE\nA,1,2020-01-01\nB,2,invalid".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/emp2/upload").file(file).param("dateMode","manual").param("uploadDate","2026-10-30T14:25:37.123"))
                .andExpect(status().isOk());
        verify(repository,times(2)).saveAndFlush(argThat(e->e.getScoreDate().equals(java.time.LocalDateTime.of(2026,10,30,14,25))));
    }
    @Test void csvAutomaticTimeIsSharedAtMinutePrecision() throws Exception {
        when(repository.saveAndFlush(any())).thenAnswer(call->call.getArgument(0));
        var file=new MockMultipartFile("file","scores.csv","text/csv","순위,닉네임,점수\n1,A,1\n2,B,2".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var before=java.time.LocalDateTime.now().withSecond(0).withNano(0);
        mvc.perform(multipart("/api/emp2/upload").file(file)).andExpect(status().isOk());
        var capture=org.mockito.ArgumentCaptor.forClass(Emp2.class);verify(repository,times(2)).saveAndFlush(capture.capture());
        var date=capture.getAllValues().getFirst().getScoreDate();
        org.assertj.core.api.Assertions.assertThat(date).isBetween(before,java.time.LocalDateTime.now().withSecond(0).withNano(0));
        org.assertj.core.api.Assertions.assertThat(capture.getAllValues()).allSatisfy(e->org.assertj.core.api.Assertions.assertThat(e.getScoreDate()).isEqualTo(date));
        org.assertj.core.api.Assertions.assertThat(date.getSecond()).isZero();org.assertj.core.api.Assertions.assertThat(date.getNano()).isZero();
    }
    @Test void csvInvalidManualTimeNeverReachesTheService() throws Exception {
        var service=mock(Emp2Service.class);
        var strict=MockMvcBuilders.standaloneSetup(new Emp2RestController(service)).setControllerAdvice(new ManagementRestErrors()).build();
        var file=new MockMultipartFile("file","scores.csv","text/csv","순위,닉네임,점수\n1,A,1".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for(String date:new String[]{"","2026-02-30T12:00","2026-10-30T25:00","0000-01-01T00:00","bad"})
            strict.perform(multipart("/api/emp2/upload").file(file).param("dateMode","manual").param("uploadDate",date)).andExpect(status().isBadRequest());
        strict.perform(multipart("/api/emp2/upload").file(file).param("dateMode","manual")).andExpect(status().isBadRequest());
        strict.perform(multipart("/api/emp2/upload").file(file).param("dateMode","bad")).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void strictPointTokensAreRejectedBeforeAnyServiceCall() throws Exception {
        Emp2Service service=mock(Emp2Service.class);
        MockMvc strict=MockMvcBuilders.standaloneSetup(new Emp2RestController(service))
                .setControllerAdvice(new ManagementRestErrors()).build();
        for(String point:new String[]{"-1","1000000001","1.5","\"1.5\"","\"abc\"","null","true","1.0"}) {
            String invalid=body.replace("100",point);
            strict.perform(post("/api/emp2/insert").contentType("application/json").content(invalid))
                    .andExpect(status().isBadRequest()).andExpect(content().string(org.hamcrest.Matchers.containsString("정수")));
            strict.perform(put("/api/emp2/update/42").contentType("application/json").content(invalid)).andExpect(status().isBadRequest());
        }
        strict.perform(post("/api/emp2/insert").contentType("application/json").content(body.replace("\"point\":100,","")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
    @Test void acceptsZeroMaximumAndNormalIntegersWithoutRounding() throws Exception {
        when(repository.saveAndFlush(any())).thenAnswer(call->{Emp2 e=call.getArgument(0); e.setNo(42L); return e;});
        for(String point:new String[]{"0","1000000000","100","\"100\""}) {
            mvc.perform(post("/api/emp2/insert").contentType("application/json").content(body.replace("100",point)))
                    .andExpect(status().isCreated());
        }
        verify(repository).saveAndFlush(argThat(e->e.getPoint()==0L));
        verify(repository).saveAndFlush(argThat(e->e.getPoint()==1_000_000_000L));
    }
    @Test void crudUsesExistingServiceWithMockRepository() throws Exception {
        when(repository.saveAndFlush(any())).thenAnswer(call->{Emp2 e=call.getArgument(0);e.setNo(42L);return e;});
        mvc.perform(post("/api/emp2/insert").contentType("application/json").content(body)).andExpect(status().isCreated());
        when(repository.findById(42L)).thenReturn(Optional.of(new Emp2()));
        mvc.perform(put("/api/emp2/update/42").contentType("application/json").content(body)).andExpect(status().isOk());
        mvc.perform(delete("/api/emp2/delete/42")).andExpect(status().isNoContent());
        verify(repository).delete(any());
    }
    @Test void rejectsInvalidScoreDateNameAndManualId() throws Exception {
        for(String value:new String[]{"{}",body.replace("100","-1"),body.replace("100","1000000001"),
                body.replace("100","1.5"),body.replace("2026-11-04","2026-02-30"),
                body.replace("\"A\"","\""+"가".repeat(17)+"\""),body.replace("{","{\"no\":1,")}) {
            mvc.perform(post("/api/emp2/insert").contentType("application/json").content(value)).andExpect(status().isBadRequest());
        }
        verify(repository,never()).saveAndFlush(any());
    }
    @Test void readsStatisticsAndRejectsInvalidQueries() throws Exception {
        when(repository.findAllByOrderByNoAsc()).thenReturn(List.of());
        mvc.perform(get("/api/emp2/statistics")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("\"total\":0")));
        mvc.perform(get("/api/emp2/statistics").param("basis","bad")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/emp2/selectAll").param("start","2026-11-05").param("end","2026-11-04")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/emp2/select/42")).andExpect(status().isNotFound());
    }
    @Test void csvValidationAndDuplicatesNeverTouchOracle() throws Exception {
        when(repository.saveAndFlush(any())).thenAnswer(call->call.getArgument(0));
        var valid=new MockMultipartFile("file","scores.csv","text/csv","NAME,POINT,SCORE_DATE\nA,1,2026-11-04".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/emp2/upload").file(valid)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("\"successCount\":1")));
        clearInvocations(repository);
        when(repository.existsByNameAndPointAndScoreDate(any(),any(),any())).thenReturn(true);
        mvc.perform(multipart("/api/emp2/upload").file(valid)).andExpect(status().isBadRequest()).andExpect(content().string(org.hamcrest.Matchers.containsString("\"successCount\":0")));
        verify(repository,never()).saveAndFlush(any());
    }
}
