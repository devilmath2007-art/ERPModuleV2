package jin.boot.erp.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Local script control only: no HTTP endpoint, credentials or database operations. */
@Component
@ConditionalOnProperty(name = "erp.runtime.directory")
public class ManagedShutdown {
    private final ConfigurableApplicationContext context;
    private final Path directory;
    private final String runId;

    public ManagedShutdown(ConfigurableApplicationContext context,
            @Value("${erp.runtime.directory}") String directory, @Value("${erp.runtime.id}") String runId) {
        this.context = context;
        this.directory = Path.of(directory);
        this.runId = runId;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ready() throws IOException {
        Files.writeString(directory.resolve("ready"), runId);
        Thread.ofPlatform().daemon().name("erp-local-stop").start(() -> {
            Path request = directory.resolve("stop");
            while (context.isActive()) {
                try {
                    if (Files.exists(request) && Files.readString(request).equals(runId)) {
                        context.close();
                        return;
                    }
                    Thread.sleep(500);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (IOException exception) {
                    // A transient or inaccessible request must never terminate an unrelated process.
                    try { Thread.sleep(500); }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); return; }
                }
            }
        });
    }
}
