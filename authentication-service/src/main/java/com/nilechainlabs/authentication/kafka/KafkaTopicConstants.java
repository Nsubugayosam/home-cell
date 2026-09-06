package com.nilechainlabs.authentication.kafka;

/**
 * Kafka topic names — {@code church.<domain>.events} per Home Cell's Kafka spec (Document 6).
 *
 * <p>This service only ever references these topics, never creates them — provisioning is
 * infrastructure-owned (see {@code infra/kafka/topics.conf}, the single authoritative manifest,
 * and {@code infra/kafka/init-topics.sh}, which creates exactly what it lists;
 * {@code auto.create.topics.enable=false} on the broker). Every constant here must have a
 * matching line in that manifest — {@code KafkaTopicManifestConsistencyTest} enforces that at
 * build time, so drift between the two fails the build instead of failing silently at runtime.
 */
public final class KafkaTopicConstants {

    private KafkaTopicConstants() {
    }

    /** Identity/authentication domain events (login, password, status, role changes, ...). */
    public static final String AUTHENTICATION_EVENTS = "church.identity.events";

    /** Outbound notification requests consumed by the (future) Notification Service. */
    public static final String NOTIFICATION_EVENTS = "church.notification.events";
}
