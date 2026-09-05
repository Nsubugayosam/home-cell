package com.nilechainlabs.authentication;

import com.nilechainlabs.authentication.security.SchedulerLockGuard;
import org.junit.jupiter.api.Test;

/** CI guard — see {@link SchedulerLockGuard}. */
class SchedulerLockGuardTest {

    @Test
    void allScheduledMethodsAreLockedOrExempt() {
        SchedulerLockGuard.verify(AuthenticationServiceApplication.class);
    }
}
