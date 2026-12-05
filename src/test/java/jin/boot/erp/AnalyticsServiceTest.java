package jin.boot.erp;

import jin.boot.erp.analytics.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;

class AnalyticsServiceTest {
    JdbcTemplate jdbc=mock(JdbcTemplate.class);AnalyticsClient client=mock(AnalyticsClient.class);AnalyticsService service=new AnalyticsService(jdbc,client);
    @Test void countsNullsSeparatelyAndTransmitsOnlyBoundedPoints() {
        when(jdbc.queryForMap(anyString(),any(Object[].class))).thenReturn(Map.of("TOTAL",3L,"VALID",2L));
        when(jdbc.queryForList(anyString(),eq(Long.class),any(Object[].class))).thenReturn(List.of(0L,1_000_000_000L));
        when(client.distribution(anyList(),anyLong())).thenReturn(new tools.jackson.databind.ObjectMapper().readTree("{}"));
        var response=service.distribution(null,null,1_000_000_000L);
        assertThat(response.get("excludedCount")).isEqualTo(1L);verify(client).distribution(List.of(0L,1_000_000_000L),1_000_000_000L);
        verify(jdbc).execute("SET TRANSACTION READ ONLY");
    }
    @Test void rejectsOversizedQueryBeforeLoadingRowsOrCallingBackend() {
        when(jdbc.queryForMap(anyString(),any(Object[].class))).thenReturn(Map.of("TOTAL",10001L,"VALID",10001L));
        assertThatThrownBy(()->service.distribution(null,null,10_000_000)).isInstanceOfSatisfying(ResponseStatusException.class,e->assertThat(e.getStatusCode().value()).isEqualTo(422));
        verify(client,never()).distribution(anyList(),anyLong());verify(jdbc,never()).queryForList(anyString(),eq(Long.class),any(Object[].class));
    }
    @Test void invalidPeriodWidthAndDisabledModeNeverQueryOracle() {
        assertThatThrownBy(()->service.distribution(LocalDate.of(2026,2,1),LocalDate.of(2026,1,1),100000000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->service.distribution(null,null,1)).isInstanceOf(ResponseStatusException.class);
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE)).when(client).requireEnabled();
        assertThatThrownBy(()->service.distribution(null,null,100000000)).isInstanceOf(ResponseStatusException.class);verifyNoInteractions(jdbc);
    }
}
