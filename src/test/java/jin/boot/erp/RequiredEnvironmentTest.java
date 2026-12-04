package jin.boot.erp;

import java.util.Map;
import jin.boot.erp.config.RequiredEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import static org.assertj.core.api.Assertions.*;

class RequiredEnvironmentTest {
    private StandardEnvironment environment(Map<String, Object> values) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().remove("systemEnvironment");
        environment.getPropertySources().remove("systemProperties");
        environment.getPropertySources().addFirst(new MapPropertySource("test", values));
        return environment;
    }
    @Test void missingConfigurationNamesAreClearWithoutIncludingValues() {
        var environment = environment(Map.of("DB_PASSWORD", "synthetic-test-value"));
        assertThatThrownBy(() -> new RequiredEnvironment().postProcessEnvironment(environment, new SpringApplication()))
                .hasMessageContaining("DB_URL, DB_USERNAME").hasMessageNotContaining("synthetic-test-value");
    }
    @Test void completeSettingsAndDefaultPortAreAccepted() {
        var environment = environment(Map.of("DB_URL", "jdbc:oracle:thin:@test", "DB_USERNAME", "test", "DB_PASSWORD", "synthetic-test-value"));
        assertThatCode(() -> new RequiredEnvironment().postProcessEnvironment(environment, new SpringApplication())).doesNotThrowAnyException();
    }
    @Test void invalidPortIsRejectedWithoutEchoingIt() {
        var environment = environment(Map.of("DB_URL", "test", "DB_USERNAME", "test", "DB_PASSWORD", "test", "SERVER_PORT", "invalid-private-value"));
        assertThatThrownBy(() -> new RequiredEnvironment().postProcessEnvironment(environment, new SpringApplication()))
                .hasMessageContaining("Invalid SERVER_PORT").hasMessageNotContaining("invalid-private-value");
    }
}
