package com.nilechainlabs.cell.kafka;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Enforces that {@code infra/kafka/topics.conf} — the single authoritative Kafka topic manifest
 * infrastructure provisions from — stays in sync with every topic name this service references
 * via {@link KafkaTopicConstants}. Copied verbatim from authentication-service's identical test;
 * checks a subset, not equality, since the manifest is shared platform-wide.
 */
class KafkaTopicManifestConsistencyTest {

    private static final Path MANIFEST_PATH = Path.of("..", "infra", "kafka", "topics.conf");

    @Test
    void everyDeclaredTopicConstantIsInTheInfraManifest() throws Exception {
        Set<String> manifestTopics = readManifestTopicNames();
        Set<String> declaredTopics = declaredTopicConstants();

        assertThat(manifestTopics)
                .as("infra/kafka/topics.conf should list at least one topic")
                .isNotEmpty();
        assertThat(declaredTopics)
                .as("Every KafkaTopicConstants value must have a matching line in %s — "
                        + "topics are provisioned by infrastructure, not by this service, so an "
                        + "undeclared topic will never come into existence.", MANIFEST_PATH)
                .isSubsetOf(manifestTopics);
    }

    private Set<String> declaredTopicConstants() throws IllegalAccessException {
        Set<String> topics = new HashSet<>();
        for (Field field : KafkaTopicConstants.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                field.setAccessible(true);
                topics.add((String) field.get(null));
            }
        }
        return topics;
    }

    private Set<String> readManifestTopicNames() throws Exception {
        Set<String> topics = new HashSet<>();
        for (String line : Files.readAllLines(MANIFEST_PATH)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            topics.add(trimmed.split(":")[0]);
        }
        return topics;
    }
}
