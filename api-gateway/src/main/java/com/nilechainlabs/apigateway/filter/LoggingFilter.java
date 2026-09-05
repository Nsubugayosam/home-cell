package com.nilechainlabs.apigateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Audit and correlation filter — stamps every request with an {@code X-Correlation-Id} (generating
 * one if the caller didn't send one) and logs inbound/outbound.
 */
@Component
public class LoggingFilter extends AbstractGatewayFilterFactory<LoggingFilter.Config> {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    public LoggingFilter() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            String correlationId = exchange.getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER);
            if (correlationId == null || correlationId.isEmpty()) {
                correlationId = UUID.randomUUID().toString();
            }

            ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                    .header(CORRELATION_ID_HEADER, correlationId)
                    .build();

            String finalId = correlationId;
            log.info("INBOUND [{}]: {} {}", finalId,
                    mutatedRequest.getMethod(),
                    mutatedRequest.getURI().getPath());
            return chain.filter(exchange.mutate().request(mutatedRequest).build())
                    .then(Mono.fromRunnable(() -> {
                        log.info("OUTBOUND [{}]: Status {}", finalId, exchange.getResponse().getStatusCode());
                    }));
        };
    }

    public static class Config {}
}
