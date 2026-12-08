package com.nilechainlabs.cell;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class CellServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CellServiceApplication.class, args);
    }
}
