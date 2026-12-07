package jin.boot.erp.emp3;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class Emp3DisableTest {
 @Test void nonDestructiveRecoverySwitchRemovesOnlyNewApiBean(){
  var context=new ApplicationContextRunner().withUserConfiguration(Emp3Controller.class).withBean(Emp3Insights.class,()->mock(Emp3Insights.class)).withBean(Emp3Analysis.class,()->mock(Emp3Analysis.class)).withBean(Emp3Events.class,()->mock(Emp3Events.class)).withBean(Emp3Workspace.class,()->mock(Emp3Workspace.class)).withBean(Emp3Service.class,()->mock(Emp3Service.class)).withBean(Emp3EvaluationService.class,()->mock(Emp3EvaluationService.class));
  context.withPropertyValues("erp.emp3.enabled=false").run(c->assertThat(c).doesNotHaveBean(Emp3Controller.class));
  context.withPropertyValues("erp.emp3.enabled=true").run(c->assertThat(c).hasSingleBean(Emp3Controller.class));
 }
}
