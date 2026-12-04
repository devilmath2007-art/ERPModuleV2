package jin.boot.erp;

import java.nio.file.Files;
import java.nio.file.Path;
import jin.boot.erp.config.ManagedShutdown;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ManagedShutdownTest {
    @TempDir Path directory;
    @Test void onlyMatchingLocalRequestClosesTheContext() throws Exception {
        var context = mock(ConfigurableApplicationContext.class);
        when(context.isActive()).thenReturn(true);
        var lifecycle = new ManagedShutdown(context, directory.toString(), "expected-run");
        lifecycle.ready();
        assertThat(Files.readString(directory.resolve("ready"))).isEqualTo("expected-run");
        Files.writeString(directory.resolve("stop"), "other-run");
        verify(context, after(700).never()).close();
        Files.writeString(directory.resolve("stop"), "expected-run");
        verify(context, timeout(3000)).close();
    }
}
