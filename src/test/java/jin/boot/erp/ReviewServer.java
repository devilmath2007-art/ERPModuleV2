package jin.boot.erp;

import java.nio.file.*;
import java.util.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Explicit test-only browser fixture; never packaged in WAR and never mutates Oracle accounts. */
public class ReviewServer {
    public static final String DEMO_PASSWORD="Review-only-2026!"; // Synthetic fixture, not a real account credential.
    static volatile String mode="grant";
    @TestConfiguration
    static class Accounts {
        @Bean @Primary UserDetailsService reviewUsers() {
            String encoded=new BCryptPasswordEncoder().encode(DEMO_PASSWORD);
            return name->{
                if(name.equals("review-developer"))return User.withUsername(name).password(encoded).roles("DEVELOPER").build();
                if(!name.equals("review-operator"))throw new UsernameNotFoundException("Fixture account missing");
                var authorities=new ArrayList<String>();authorities.add(mode.equals("user")?"ROLE_USER":"ROLE_OPERATOR");
                if(!mode.equals("revoke"))authorities.addAll(List.of("DEPT_READ","EMP2_READ"));
                return User.withUsername(name).password(encoded).authorities(authorities.toArray(String[]::new)).disabled(mode.equals("disabled")).build();
            };
        }
    }
    public static void main(String[] args) throws Exception {
        var app=new SpringApplication(ErpModuleV1Application.class,Accounts.class);
        var context=app.run(args);
        Path command=Path.of(".runtime/review-command");
        Thread.ofPlatform().daemon().start(()->{
            String last="";
            while(context.isActive())try {
                if(Files.exists(command)){
                    String next=Files.readString(command);
                    if(!next.equals(last)){
                        last=next;String selected=next.strip().split("\\s+")[0];
                        var events=context.getBean(jin.boot.erp.security.PermissionEvents.class);
                        if(selected.equals("reconnect"))events.closeUser("review-operator");
                        else {mode=selected;events.changed(new jin.boot.erp.security.PermissionEvents.Changed("review-operator"));}
                    }
                }
                Files.writeString(Path.of(".runtime/review-sse-count"),Integer.toString(context.getBean(jin.boot.erp.security.PermissionEvents.class).connectionCount()));
                Thread.sleep(100);
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();return;}catch(Exception ignored){return;}
        });
    }
}
