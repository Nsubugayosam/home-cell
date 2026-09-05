package com.nilechainlabs.authentication.kafka;

/** Kafka topic names — {@code church.<domain>.events} per Home Cell's Kafka spec (Document 6). */
public final class KafkaTopicConstants {

    private KafkaTopicConstants() {
    }

    /** Identity/authentication domain events (login, password, status, role changes, ...). */
    public static final String AUTHENTICATION_EVENTS = "church.identity.events";

    /** Outbound notification requests consumed by the (future) Notification Service. */
    public static final String NOTIFICATION_EVENTS = "church.notification.events";
}
