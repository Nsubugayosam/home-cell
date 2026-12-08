package com.nilechainlabs.cell.kafka;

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

    /** Cell domain events (created, updated, activated, deactivated, capacity/location/schedule
     *  changes). Consumed by the future Matching Service (its own projection), Membership Service
     *  ({@code CellDeactivated} only), and Audit Service. */
    public static final String CELL_EVENTS = "church.cell.events";
}
