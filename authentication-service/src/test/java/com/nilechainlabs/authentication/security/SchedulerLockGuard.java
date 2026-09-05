package com.nilechainlabs.authentication.security;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CI guard: every {@code @Scheduled} method under a given application's package must be annotated
 * either {@link SchedulerLockExempt} (deliberately unlocked — e.g. per-instance in-memory state)
 * or the real distributed {@code @SchedulerLock} (this service, unlike api-gateway/discovery-service,
 * has a working ShedLock table — see {@code V3__shedlock.sql}) — otherwise a future scheduled job
 * can silently ship without anyone deciding whether it's safe to run unlocked on every replica.
 */
public final class SchedulerLockGuard {

    private SchedulerLockGuard() {
    }

    public static void verify(Class<?> applicationClass) {
        JavaClasses classes = new ClassFileImporter().importPackages(applicationClass.getPackageName());
        for (var javaClass : classes) {
            for (JavaMethod method : javaClass.getMethods()) {
                if (method.isAnnotatedWith(Scheduled.class)) {
                    boolean guarded = method.isAnnotatedWith(SchedulerLockExempt.class)
                            || method.isAnnotatedWith(SchedulerLock.class);
                    assertThat(guarded)
                            .as("%s.%s is @Scheduled but neither @SchedulerLockExempt nor @SchedulerLock",
                                    javaClass.getSimpleName(), method.getName())
                            .isTrue();
                }
            }
        }
    }
}
