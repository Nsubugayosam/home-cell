package com.nilechainlabs.apigateway.filter;

import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Canonicalizes client-IP headers at the gateway so downstream services can trust them.
 *
 * Rules:
 * - If the direct peer is trusted, preserve the provided X-Forwarded-For chain.
 * - If the direct peer is not trusted, discard supplied forwarding headers and use peer IP.
 * - Always forward canonical headers (X-Forwarded-For, X-Real-IP, X-Client-IP).
 */
@Component
public class TrustedClientIpForwardingFilter implements GlobalFilter, Ordered {

    private static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String HEADER_X_REAL_IP = "X-Real-IP";
    private static final String HEADER_X_CLIENT_IP = "X-Client-IP";

    private final List<CidrRange> trustedProxyRanges;

    public TrustedClientIpForwardingFilter(
            @Value("${app.trusted-proxy-cidrs:127.0.0.1/32,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16}")
            String trustedProxyCidrs
    ) {
        this.trustedProxyRanges = parseCidrs(trustedProxyCidrs);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String peerIp = extractPeerIp(request);
        if (peerIp == null || peerIp.isBlank()) {
            return chain.filter(exchange);
        }

        List<String> inboundChain = parseForwardedFor(request.getHeaders().getFirst(HEADER_X_FORWARDED_FOR));
        boolean trustedPeer = isTrustedProxy(peerIp);

        List<String> effectiveChain = trustedPeer && !inboundChain.isEmpty()
                ? inboundChain
                : List.of(peerIp);
        String clientIp = effectiveChain.get(0);
        String canonicalForwardedFor = String.join(", ", effectiveChain);

        ServerHttpRequest mutated = request.mutate()
                .headers(headers -> {
                    headers.remove(HEADER_X_FORWARDED_FOR);
                    headers.remove(HEADER_X_REAL_IP);
                    headers.remove(HEADER_X_CLIENT_IP);
                    headers.add(HEADER_X_FORWARDED_FOR, canonicalForwardedFor);
                    headers.add(HEADER_X_REAL_IP, clientIp);
                    headers.add(HEADER_X_CLIENT_IP, clientIp);
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    @Override
    public int getOrder() {
        // Run early so every route filter and downstream service sees canonicalized headers.
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }

    private boolean isTrustedProxy(String ipAddress) {
        for (CidrRange range : trustedProxyRanges) {
            if (range.contains(ipAddress)) {
                return true;
            }
        }
        return false;
    }

    private static String extractPeerIp(ServerHttpRequest request) {
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        if (remoteAddress == null || remoteAddress.getAddress() == null) {
            return null;
        }
        return remoteAddress.getAddress().getHostAddress();
    }

    private static List<String> parseForwardedFor(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return List.of();
        }
        List<String> parts = new ArrayList<>();
        for (String token : headerValue.split(",")) {
            String candidate = token.trim();
            if (!candidate.isBlank() && !"unknown".equalsIgnoreCase(candidate)) {
                parts.add(candidate);
            }
        }
        return parts;
    }

    private static List<CidrRange> parseCidrs(String rawCidrs) {
        if (rawCidrs == null || rawCidrs.isBlank()) {
            return List.of();
        }
        List<CidrRange> matchers = new ArrayList<>();
        Arrays.stream(rawCidrs.split(","))
                .map(String::trim)
                .map(s -> s.toLowerCase(Locale.ROOT))
                .filter(s -> !s.isBlank())
                .forEach(cidr -> matchers.add(CidrRange.parse(cidr)));
        return List.copyOf(matchers);
    }

    private record CidrRange(BigInteger networkAddress, BigInteger mask, int byteLength) {

        static CidrRange parse(String cidr) {
            String[] parts = cidr.split("/");
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid CIDR: " + cidr);
            }

            try {
                InetAddress base = InetAddress.getByName(parts[0]);
                int prefixLength = Integer.parseInt(parts[1]);
                int bitLength = base.getAddress().length * 8;
                if (prefixLength < 0 || prefixLength > bitLength) {
                    throw new IllegalArgumentException("Invalid CIDR prefix length: " + cidr);
                }

                BigInteger mask = maskFor(prefixLength, bitLength);
                BigInteger network = toBigInt(base).and(mask);
                return new CidrRange(network, mask, base.getAddress().length);
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid CIDR: " + cidr, e);
            }
        }

        boolean contains(String ipAddress) {
            try {
                InetAddress candidate = InetAddress.getByName(ipAddress);
                if (candidate.getAddress().length != byteLength) {
                    return false;
                }
                return toBigInt(candidate).and(mask).equals(networkAddress);
            } catch (Exception ignored) {
                return false;
            }
        }

        private static BigInteger toBigInt(InetAddress address) {
            return new BigInteger(1, address.getAddress());
        }

        private static BigInteger maskFor(int prefixLength, int bitLength) {
            if (prefixLength == 0) {
                return BigInteger.ZERO;
            }
            BigInteger allOnes = BigInteger.ONE.shiftLeft(bitLength).subtract(BigInteger.ONE);
            return allOnes.shiftRight(bitLength - prefixLength).shiftLeft(bitLength - prefixLength);
        }
    }
}
