package jin.boot.erp;

import jin.boot.erp.entity.Emp2;
import jin.boot.erp.repository.Emp2Repository;
import jin.boot.erp.service.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class Emp2CsvTest {
    Emp2Repository scores=mock(Emp2Repository.class);
    Emp2Service service=new Emp2Service(scores);
    InputStream csv(String text) { return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)); }
    @Test void selectedUploadTimeOverridesStandardDatesAndNormalizesOnlyNewRows() throws Exception {
        var selected=java.time.LocalDateTime.of(2026,10,30,14,25,37,123456789);
        var batch=new Emp2Csv().parse(csv("NAME,POINT,SCORE_DATE\nA,1,2020-01-01\nB,2,bad-date"),selected);
        assertThat(batch.errors()).isEmpty();assertThat(batch.rows()).hasSize(2);
        assertThat(batch.rows()).allSatisfy(row->assertThat(row.score().getScoreDate()).isEqualTo(java.time.LocalDateTime.of(2026,10,30,14,25)));
    }
    @Test void selectedUploadTimeKeepsDuplicateValidationAndAllOrNothingBehavior() {
        var selected=java.time.LocalDateTime.of(2026,10,30,14,25);
        assertThatThrownBy(()->service.importCsv(csv("NAME,POINT,SCORE_DATE\nA,1,2020-01-01\nA,1,2021-01-01"),selected)).isInstanceOf(CsvUploadException.class);
        when(scores.existsByNameAndPointAndScoreDate(anyString(),anyLong(),eq(selected))).thenReturn(true);
        assertThatThrownBy(()->service.importCsv(csv("순위,닉네임,점수\n1,A,1"),selected)).isInstanceOf(CsvUploadException.class);
        verify(scores,never()).saveAndFlush(any());
    }

    @Test void readsOriginalFixtureWithoutModificationOrRepositoryAccess() throws Exception {
        var path=java.nio.file.Path.of("test-data", "1-2월.csv");
        byte[] before=java.nio.file.Files.readAllBytes(path);
        var start=java.time.LocalDateTime.now().withNano(0);
        var batch=new Emp2Csv().parse(new ByteArrayInputStream(before));
        var end=java.time.LocalDateTime.now().withNano(0);
        assertThat(batch.errors()).isEmpty();assertThat(batch.totalRows()).isEqualTo(91);
        assertThat(batch.rows()).hasSize(91);
        var first=batch.rows().getFirst().score();
        assertThat(first.getName()).isEqualTo("Neymar Uzumaki");
        assertThat(first.getPoint()).isEqualTo(108_659_813L);
        assertThat(batch.rows()).allSatisfy(row->{
            assertThat(row.score().getNo()).isNull();
            assertThat(row.score().getScoreDate()).isBetween(start,end).isEqualTo(first.getScoreDate());
        });
        assertThat(batch.rows()).anySatisfy(row->assertThat(row.score().getName()).isEqualTo("일봉구리 ilbong"));
        assertThat(java.nio.file.Files.readAllBytes(path)).isEqualTo(before);
        verifyNoInteractions(scores);
    }

    @Test void originalHeadersCanBeReorderedAndRankIsReadButNotStored() throws Exception {
        var batch=new Emp2Csv().parse(csv("\uFEFF점수,순위,닉네임\r\n\"1,234\",9,한글\r\n"));
        assertThat(batch.errors()).isEmpty();
        var score=batch.rows().getFirst().score();
        assertThat(score.getName()).isEqualTo("한글");assertThat(score.getPoint()).isEqualTo(1234L);
        assertThat(score.getNo()).isNull();assertThat(score.getScoreDate()).isNotNull();
    }

    @Test void standardCsvRetainsExplicitDatesAndFillsOnlyBlankDates() throws Exception {
        var start=java.time.LocalDateTime.now().withNano(0);
        var batch=new Emp2Csv().parse(csv("NAME,POINT,SCORE_DATE\nA,\"1,000\",\nB,2,2026-10-30\nC,3,\"\""));
        var end=java.time.LocalDateTime.now().withNano(0);
        assertThat(batch.errors()).isEmpty();
        assertThat(batch.rows().get(0).score().getScoreDate()).isBetween(start,end);
        assertThat(batch.rows().get(2).score().getScoreDate()).isEqualTo(batch.rows().get(0).score().getScoreDate());
        assertThat(batch.rows().get(1).score().getScoreDate()).isEqualTo(java.time.LocalDate.of(2026,10,30).atStartOfDay());
        assertThat(batch.rows().get(0).score().getPoint()).isEqualTo(1000L);
    }

    @Test void invalidOriginalScoresNamesAndStructuresCancelAllRowsBeforeRepositoryAccess() {
        for(String point:new String[]{"1.5","-1","1000000001","abc","1,2","1,234.5",""}) {
            String text="순위,닉네임,점수\n1,A,1\n2,B,\""+point+"\"";
            assertThatThrownBy(()->service.importCsv(csv(text))).isInstanceOfSatisfying(CsvUploadException.class,
                    e->assertThat(e.getErrors().getFirst()).startsWith("3행:"));
        }
        assertThatThrownBy(()->service.importCsv(csv("순위,닉네임,점수\n1,"+"가".repeat(17)+",1"))).isInstanceOf(CsvUploadException.class);
        for(String header:new String[]{"순위,NAME,점수","닉네임,점수","순위,닉네임,닉네임","NAME,POINT,SCORE_DATE,EXTRA"})
            assertThatThrownBy(()->service.importCsv(csv(header+"\n1,A,1"))).isInstanceOfSatisfying(CsvUploadException.class,
                    e->assertThat(e.getErrors().getFirst()).contains("지원하는 헤더"));
        verifyNoInteractions(scores);
    }

    @Test void originalAndBlankDateDuplicatesUseTheExistingAllOrNothingRule() {
        for(String text:new String[]{"순위,닉네임,점수\n1,A,\"1,000\"\n2,A,1000", "NAME,POINT,SCORE_DATE\nA,1,\nA,1,"})
            assertThatThrownBy(()->service.importCsv(csv(text))).isInstanceOfSatisfying(CsvUploadException.class,
                    e->assertThat(e.getErrors().getFirst()).startsWith("3행:"));
        when(scores.existsByNameAndPointAndScoreDate(anyString(),anyLong(),any())).thenReturn(true);
        assertThatThrownBy(()->service.importCsv(csv("순위,닉네임,점수\n1,한글,\"1,000\""))).isInstanceOf(CsvUploadException.class);
        verify(scores,never()).saveAndFlush(any());
    }

    @Test void originalRowsReachOnlyMockRepositoryAfterAllValidationPasses() throws Exception {
        assertThat(service.importCsv(csv("순위,닉네임,점수\n1,한글,\"1,234\"\n2,B,0"))).isEqualTo(2);
        verify(scores).saveAndFlush(argThat(score->score.getName().equals("한글")&&score.getPoint()==1234L&&score.getNo()==null));
        verify(scores,times(2)).saveAndFlush(any());
    }

    @Test void acceptsBomReorderedColumnsQuotesCrLfAndBothDateFormats() throws Exception {
        String text="\uFEFFPOINT,NAME,SCORE_DATE\r\n0,\"A,\"\"B\"\"\",2026-10-30\r\n1000000000,테스트,2026-10-30T12:34:56\r\n";
        var batch=new Emp2Csv().parse(csv(text));
        assertThat(batch.errors()).isEmpty(); assertThat(batch.rows()).hasSize(2);
        assertThat(batch.rows().getFirst().score().getName()).isEqualTo("A,\"B\"");
        assertThat(service.importCsv(csv(text))).isEqualTo(2);
        verify(scores,times(2)).saveAndFlush(any());
    }

    @Test void invalidRowsReportLinesAndPreventAllWrites() {
        String text="NAME,POINT,SCORE_DATE\nA,1,2026-10-30\nB,-1,2026-10-30\nC,1,2026-02-30\n,1,2026-10-30\n";
        assertThatThrownBy(() -> service.importCsv(csv(text))).isInstanceOfSatisfying(CsvUploadException.class,e -> {
            assertThat(e.getTotalRows()).isEqualTo(4); assertThat(e.getErrors()).hasSize(3);
            assertThat(e.getErrors().getFirst()).startsWith("3행:");
        });
        verifyNoInteractions(scores);
    }

    @Test void badHeaderAndMalformedQuoteCannotSave() {
        assertThatThrownBy(() -> service.importCsv(csv("NO,NAME,POINT\n1,A,2"))).isInstanceOf(CsvUploadException.class);
        assertThatThrownBy(() -> service.importCsv(csv("NAME,POINT,SCORE_DATE\n\"A,1,2026-10-30"))).isInstanceOfSatisfying(CsvUploadException.class,e -> assertThat(e.getErrors().getFirst()).startsWith("2행:"));
        verifyNoInteractions(scores);
    }

    @Test void multilineValuesKeepPhysicalErrorLineNumbers() throws Exception {
        var batch=new Emp2Csv().parse(csv("NAME,POINT,SCORE_DATE\n\"A\nB\",1,2026-10-30\nC,x,2026-10-30\n"));
        assertThat(batch.errors().getFirst()).startsWith("4행:");
    }

    @Test void databaseFailureAbortsRemainingRowsWithLineNumber() {
        when(scores.saveAndFlush(any(Emp2.class))).thenThrow(new DataIntegrityViolationException("mock"));
        assertThatThrownBy(() -> service.importCsv(csv("NAME,POINT,SCORE_DATE\nA,1,2026-10-30\nB,2,2026-10-30")))
                .isInstanceOfSatisfying(CsvUploadException.class,e -> assertThat(e.getErrors().getFirst()).startsWith("2행:"));
        verify(scores,times(1)).saveAndFlush(any());
    }

    @Test void duplicateRowsOrExistingDatabaseRecordsCancelBeforeSaving() {
        String text="NAME,POINT,SCORE_DATE\nA,1,2026-10-30\nA,1,2026-10-30";
        assertThatThrownBy(() -> service.importCsv(csv(text))).isInstanceOfSatisfying(CsvUploadException.class,e -> assertThat(e.getErrors().getFirst()).startsWith("3행:"));
        when(scores.existsByNameAndPointAndScoreDate(anyString(),anyLong(),any())).thenReturn(true);
        assertThatThrownBy(() -> service.importCsv(csv("NAME,POINT,SCORE_DATE\nA,1,2026-10-30"))).isInstanceOf(CsvUploadException.class);
        verify(scores,never()).saveAndFlush(any());
    }
}
