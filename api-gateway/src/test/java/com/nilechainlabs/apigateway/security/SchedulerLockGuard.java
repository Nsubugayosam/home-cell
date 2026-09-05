package com.nilechainlabs.apigateway.security;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import org.springframework.scheduling.annotation.Scheduled;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CI guard: every {@code @Scheduled} method under a given application's package must be annotated
 * {@link SchedulerLockExempt} (this service carries no distributed-lock dependency, so that's the
 * only acceptable annotation here) — otherwise a future scheduled job can silently ship without
 * anyone deciding whether it's safe to run unlocked on every replica.
 */
public final class SchedulerLockGuard {

    private SchedulerLockGuard() {
    }

    public static void verify(Class<?> applicationClass) {
        JavaClasses classes = new ClassFileImporter().importPackages(applicationClass.getPackageName());
        for (var javaClass : classes) {
            for (JavaMethod method : javaClass.getMethods()) {
                if (method.isAnnotatedWith(Scheduled.class)) {
                    assertThat(method.isAnnotatedWith(SchedulerLockExempt.class))
                            .as("%s.%s is @Scheduled but neither @SchedulerLockExempt nor distributed-locked",
                                    javaClass.getSimpleName(), method.getName())
                            .isTrue();
                }
            }
        }
    }
}
