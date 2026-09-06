package com.nilechainlabs.authentication.kafka;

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
 * via {@link KafkaTopicConstants}. Reads the manifest directly by relative path (Maven Surefire's
 * working directory is this module's root, so {@code ../infra/kafka/topics.conf} is the repo-root
 * manifest) rather than duplicating its contents here, so the two structurally cannot drift
 * without this test catching it — a topic name added to one side and not the other fails the
 * build instead of failing silently at runtime once {@code auto.create.topics.enable=false}
 * refuses to serve it.
 *
 * <p>Checks a subset, not equality: the manifest is shared platform-wide and will grow to include
 * other services' topics (Cell, Membership, Matching, ...) without this service's own test needing
 * to change.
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
