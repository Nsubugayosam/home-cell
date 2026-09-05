package com.nilechainlabs.apigateway.filter;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayPathNormalizerTest {

    @Test
    void leavesAnAlreadyCanonicalPathUnchanged() {
        assertThat(GatewayPathNormalizer.normalize("/api/v1/auth/login")).isEqualTo("/api/v1/auth/login");
    }

    @Test
    void resolvesLiteralDotDotSegments() {
        assertThat(GatewayPathNormalizer.normalize("/api/v1/auth/login/../../admin/users"))
                .isEqualTo("/api/v1/admin/users");
    }

    @Test
    void decodesPercentEncodedDotDotSegments() {
        assertThat(GatewayPathNormalizer.normalize("/api/v1/auth/login/%2e%2e/%2e%2e/admin/users"))
                .isEqualTo("/api/v1/admin/users");
    }

    @Test
    void decodesDoublyPercentEncodedDotDotSegments() {
        assertThat(GatewayPathNormalizer.normalize("/api/v1/auth/login/%252e%252e/%252e%252e/admin"))
                .isEqualTo("/api/v1/admin");
    }

    @Test
    void collapsesRepeatedSlashes() {
        assertThat(GatewayPathNormalizer.normalize("/api/v1//auth///login")).isEqualTo("/api/v1/auth/login");
    }

    @Test
    void doesNotResolveDotDotPastRoot() {
        assertThat(GatewayPathNormalizer.normalize("/../../etc/passwd")).isEqualTo("/etc/passwd");
    }

    @Test
    void blankPathNormalizesToRoot() {
        assertThat(GatewayPathNormalizer.normalize("")).isEqualTo("/");
    }
}
