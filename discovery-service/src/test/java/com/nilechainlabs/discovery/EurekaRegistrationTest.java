package com.nilechainlabs.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises discovery-service's actual job — being the Eureka registry every other backend service
 * registers with and discovers peers through — over a real HTTP client against the randomly-bound
 * test port, since Eureka's registration/query/deregistration REST API is Jersey-served and isn't
 * reachable via MockMvc.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EurekaRegistrationTest {

    @LocalServerPort
    private int port;

    private final TestRestTemplate restTemplate = new TestRestTemplate();

    private static final String APP_ID = "TEST-CLIENT-SERVICE";
    private static final String INSTANCE_ID = "test-client-service:8099";

    @Test
    void registeredInstanceIsDiscoverableAndCanBeDeregistered() {
        String appUrl = "http://localhost:" + port + "/eureka/apps/" + APP_ID;

        HttpHeaders registerHeaders = new HttpHeaders();
        registerHeaders.setContentType(MediaType.APPLICATION_JSON);
        registerHeaders.setAccept(List.of(MediaType.APPLICATION_JSON));
        String instanceInfoJson = """
                {
                  "instance": {
                    "instanceId": "%s",
                    "hostName": "test-client-service",
                    "app": "%s",
                    "ipAddr": "127.0.0.1",
                    "status": "UP",
                    "port": { "$": 8099, "@enabled": "true" },
                    "dataCenterInfo": {
                      "@class": "com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo",
                      "name": "MyOwn"
                    }
                  }
                }
                """.formatted(INSTANCE_ID, APP_ID);

        // 1. Register — in production every backend service does this automatically on startup via
        // its EurekaClient; here it's driven directly against the REST API to prove the registry
        // genuinely accepts and stores a real instance, not just that the app boots.
        ResponseEntity<Void> registerResponse = restTemplate.exchange(
                appUrl, HttpMethod.POST, new HttpEntity<>(instanceInfoJson, registerHeaders), Void.class);
        assertThat(registerResponse.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // 2. Discover — every inter-service Eureka lookup on the platform relies on exactly this path.
        HttpHeaders queryHeaders = new HttpHeaders();
        queryHeaders.setAccept(List.of(MediaType.APPLICATION_JSON));
        ResponseEntity<String> queryResponse = restTemplate.exchange(
                appUrl, HttpMethod.GET, new HttpEntity<>(queryHeaders), String.class);
        assertThat(queryResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(queryResponse.getBody()).contains(INSTANCE_ID);

        // 3. Deregister — mirrors graceful shutdown, and keeps this test from leaving a phantom
        // instance behind for any other test in the same JVM/context.
        ResponseEntity<Void> deregisterResponse = restTemplate.exchange(
                appUrl + "/" + INSTANCE_ID, HttpMethod.DELETE, HttpEntity.EMPTY, Void.class);
        assertThat(deregisterResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
