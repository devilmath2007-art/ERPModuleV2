package jin.boot.erp;

import jin.boot.erp.config.ApiCorsConfig;
import jin.boot.erp.controller.EmpRestController;
import jin.boot.erp.service.EmpService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ApiCorsConfigTest {
    private static final String[] ORIGINS = {
            "http://localhost:8081", "http://172.30.1.59:8081"
    };
    private AnnotationConfigWebApplicationContext context;
    private MockMvc mvc;
    private EmpService service;

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({ApiCorsConfig.class, EmpRestController.class, OutsideApi.class})
    static class TestConfig {
        @Bean EmpService empService() { return mock(EmpService.class); }
    }

    @RestController
    static class OutsideApi {
        @GetMapping("/cors-test-outside") String get() { return "ok"; }
    }

    @BeforeEach
    void setUp() {
        // No Spring Boot application, datasource, repositories or Oracle connection.
        context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        context.register(TestConfig.class);
        context.refresh();
        service = context.getBean(EmpService.class);
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterEach
    void close() { context.close(); }

    @Test
    void allowedOriginsReceiveExactOriginOnGetWithoutCredentials() throws Exception {
        when(service.findAll()).thenReturn(List.of());
        for (String origin : ORIGINS) {
            mvc.perform(get("/api/emp/selectAll").header("Origin", origin))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", origin))
                    .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
                    .andExpect(content().json("[]"));
        }
        verify(service, times(2)).findAll();
        verifyNoMoreInteractions(service);
    }

    @Test
    void preflightAllowsOnlyConfiguredMethodsAndNeededHeadersWithoutCallingService() throws Exception {
        for (String origin : ORIGINS) {
            for (String method : new String[]{"GET", "POST", "PUT", "DELETE", "OPTIONS"}) {
                mvc.perform(options("/api/emp/selectAll")
                                .header("Origin", origin)
                                .header("Access-Control-Request-Method", method)
                                .header("Access-Control-Request-Headers", "content-type,accept"))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Access-Control-Allow-Origin", origin))
                        .andExpect(header().string("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS"))
                        .andExpect(header().string("Access-Control-Allow-Headers", "content-type, accept"))
                        .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
            }
        }
        verifyNoInteractions(service);
    }

    @Test
    void rejectsOtherOriginsForGetAndPreflight() throws Exception {
        for (String origin : new String[]{"http://localhost:5173", "http://127.0.0.1:8081", "https://example.com"}) {
            mvc.perform(get("/api/emp/selectAll").header("Origin", origin))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
            mvc.perform(options("/api/emp/selectAll").header("Origin", origin)
                            .header("Access-Control-Request-Method", "POST"))
                    .andExpect(status().isForbidden())
                    .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        }
        verifyNoInteractions(service);
    }

    @Test
    void rejectsUnconfiguredMethodAndHeader() throws Exception {
        mvc.perform(options("/api/emp/selectAll").header("Origin", ORIGINS[0])
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(options("/api/emp/selectAll").header("Origin", ORIGINS[0])
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        verifyNoInteractions(service);
    }

    @Test
    void doesNotEnableCorsOutsideApi() throws Exception {
        mvc.perform(get("/cors-test-outside").header("Origin", ORIGINS[0]))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(options("/cors-test-outside").header("Origin", ORIGINS[0])
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        verifyNoInteractions(service);
    }

    @Test
    void existingRequestsWithoutOriginRemainUnchanged() throws Exception {
        when(service.findAll()).thenReturn(List.of());
        mvc.perform(get("/api/emp/selectAll"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
                .andExpect(content().json("[]"));
        verify(service).findAll();
        verifyNoMoreInteractions(service);
    }
}

