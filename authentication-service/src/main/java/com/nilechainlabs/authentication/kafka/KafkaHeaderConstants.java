package com.nilechainlabs.authentication.kafka;

/** Kafka record header names used alongside the JSON envelope body. */
public final class KafkaHeaderConstants {

    private KafkaHeaderConstants() {
    }

    /** Simple class name of the published payload — lets a multi-purpose topic's consumers filter
     *  by header instead of deserializing every record to find out what it is. */
    public static final String EVENT_TYPE = "eventType";
}
