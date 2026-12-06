package jin.boot.erp.emp3;
import java.util.*;import org.junit.jupiter.api.Test;import jin.boot.erp.security.PermissionEvents;
import static org.mockito.Mockito.*;import static org.assertj.core.api.Assertions.*;
class Emp3EventsTest {
 @Test void changedAccessNotifiesOnlyAnAlreadyAuthorizedWatchingSession(){var source=mock(Emp3RevisionSource.class);var sse=mock(PermissionEvents.class);when(sse.activeUsernames()).thenReturn(Set.of("hr","unrelated"));when(source.snapshot("hr","dataset")).thenReturn("v1","v2");var events=new Emp3Events(source,sse);events.watch("hr","dataset");events.poll();verify(sse).invalidateEmp3("hr");verify(sse,never()).invalidateEmp3("unrelated");}
 @Test void databaseFailureClearsExistingViewAndInactiveWatchesAreRemoved(){var source=mock(Emp3RevisionSource.class);var sse=mock(PermissionEvents.class);when(sse.activeUsernames()).thenReturn(Set.of("hr"));when(source.snapshot("hr","d")).thenReturn("v1").thenThrow(new IllegalStateException());var events=new Emp3Events(source,sse);events.watch("hr","d");events.poll();verify(sse).invalidateEmp3("hr");assertThat(events.watches).isEmpty();}
 @Test void committedDataEventCarriesNoHrValuesAndDoesNotBroadcastToStrangers(){var source=mock(Emp3RevisionSource.class);var sse=mock(PermissionEvents.class);when(sse.activeUsernames()).thenReturn(Set.of("hr","other"));var events=new Emp3Events(source,sse);events.watch("hr","d");events.watch("other","d");events.changed(new Emp3Events.Changed("d","hr"));verify(sse).invalidateEmp3("hr");verify(sse,never()).invalidateEmp3("other");}
}
