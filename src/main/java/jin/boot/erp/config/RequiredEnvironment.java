package jin.boot.erp.config;

import java.util.ArrayList;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/** Validate names only, before datasource binding can disclose a rejected value. */
public class RequiredEnvironment implements EnvironmentPostProcessor, Ordered {
    @Override public int getOrder() { return ConfigDataEnvironmentPostProcessor.ORDER + 1; }

    @Override public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        var missing = new ArrayList<String>();
        for (String name : new String[]{"DB_URL", "DB_USERNAME", "DB_PASSWORD"}) {
            String value;
            try { value = environment.getProperty(name); }
            catch (IllegalArgumentException exception) { value = null; }
            if (value == null || value.isBlank()) missing.add(name);
        }
        if (!missing.isEmpty()) throw new IllegalStateException(
                "Missing configuration: " + String.join(", ", missing) + ". Run setup.bat or set OS environment variables.");
        String port = environment.getProperty("SERVER_PORT", "8088");
        if (!port.matches("[0-9]{1,5}") || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535)
            throw new IllegalStateException("Invalid SERVER_PORT: use an integer from 1 to 65535.");
    }
}
