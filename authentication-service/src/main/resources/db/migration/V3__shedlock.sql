-- TSK-W2-011: ShedLock distributed-lock table. Standard shape required by
-- shedlock-provider-jdbc-template (net.javacrumbs.shedlock) — do not rename columns.
--
-- This service's only current @Scheduled job (AuthService.cleanExpiredOtps) is deliberately
-- exempted (@SchedulerLockExempt — it sweeps per-instance in-memory OTP maps, not the database),
-- so no lock is acquired against this table today. It exists for the same reason every other
-- DB-backed service gets one unconditionally: the next @Scheduled job added here that genuinely
-- needs cross-replica locking must not also require a migration before it can use @SchedulerLock.
CREATE TABLE shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
