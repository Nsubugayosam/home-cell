package com.nilechainlabs.discovery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

// This service has no database of its own; without this exclusion Spring Boot's
// DataSourceAutoConfiguration tries to build a HikariDataSource with no spring.datasource.*
// configured (pulled in transitively via the JWT resource-server starter), which fails context
// startup entirely.
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@EnableEurekaServer
public class DiscoveryServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(DiscoveryServiceApplication.class, args);
    }
}
