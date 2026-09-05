package com.nilechainlabs.apigateway.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Profile("!prod")
@Component
@ConditionalOnProperty(prefix = "app", name = "seed-demo-data", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

    @Override
    public void run(ApplicationArguments args) {
        log.info("api-gateway is ready. No data pre-seeded.");
    }
}
