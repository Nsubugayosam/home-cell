package com.nilechainlabs.discovery.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Asserts the ops-admin log-level endpoint requires authentication, while every other endpoint
 * (Eureka registration/dashboard, actuator health used by the docker-compose healthcheck) stays
 * reachable with no token — a regression here would either reopen the log-level endpoint to anyone
 * or break service discovery platform-wide.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void actuatorLoggersRejectsUnauthenticatedRequests() throws Exception {
        mockMvc.perform(get("/actuator/loggers"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actuatorHealthRemainsPublic() throws Exception {
        // Sanity check that the security chain isn't accidentally locking down more than
        // /actuator/loggers — docker-compose's own healthcheck depends on this staying open, as
        // does Eureka's own (Jersey-served, not MockMvc-reachable) client registration API.
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void actuatorPrometheusIsExposedAndPublic() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk());
    }
}
