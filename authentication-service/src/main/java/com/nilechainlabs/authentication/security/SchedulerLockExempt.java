package com.nilechainlabs.authentication.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a {@code @Scheduled} method as deliberately exempt from distributed locking — e.g. because
 * it only ever touches per-instance in-memory state, so every replica must run it independently.
 * A scheduler-lock-discipline test can fail a {@code @Scheduled} method that carries neither this
 * annotation nor a real {@code @net.javacrumbs.shedlock.spring.annotation.SchedulerLock}, so a
 * future job can't accidentally skip the decision.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SchedulerLockExempt {
    /** Why this job doesn't need a distributed lock. */
    String reason();
}
