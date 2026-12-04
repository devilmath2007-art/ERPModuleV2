
package jin.boot.erp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class ErpModuleV1Application {
    public static void main(String[] args) throws Exception {
        var context = SpringApplication.run(ErpModuleV1Application.class, args);

        System.out.println("SpringBootHRReact 실행 완료");
        System.out.println("메인 화면: http://localhost:8088/");
        System.out.println("부서 관리: http://localhost:8088/DeptSelectView");
        System.out.println("사원 관리: http://localhost:8088/EmpSelectView");
        System.out.println("점수 관리: http://localhost:8088/Emp2SelectView");
        // 실행 완료 후 기본 브라우저에서 메인 화면 자동 열기
        if (context.getEnvironment().getProperty("erp.browser.enabled", Boolean.class, true)) {
            String port = context.getEnvironment().getProperty("local.server.port", "8088");
            new ProcessBuilder("cmd", "/c", "start", "http://localhost:" + port + "/").start();
        }
    }
}
