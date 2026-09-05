package com.nilechainlabs.apigateway;

import com.nilechainlabs.apigateway.security.SchedulerLockGuard;
import org.junit.jupiter.api.Test;

/**
 * CI guard — see {@link SchedulerLockGuard}.
 *
 * <p>api-gateway has no {@code DataSource} ({@code DataSourceAutoConfiguration} is explicitly
 * excluded), so it carries no {@code shedlock} table and neither of its two {@code @Scheduled}
 * jobs uses a distributed lock — both are correctly {@code @SchedulerLockExempt} instead
 * (per-instance in-memory state). This test still runs here to catch a future job that's neither.
 */
class SchedulerLockGuardTest {

    @Test
    void allScheduledMethodsAreLockedOrExempt() {
        SchedulerLockGuard.verify(ApiGatewayApplication.class);
    }
}
