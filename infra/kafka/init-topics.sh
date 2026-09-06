#!/bin/sh
# Home Cell Kafka topic provisioning — infrastructure-owned, not application-owned.
#
# Reads the topic list from topics.conf (mounted alongside this script) rather than embedding it
# here, so that file stays the single authoritative manifest — see its own header comment for the
# full contract. Application services never create topics themselves; they only reference these
# same names (auto.create.topics.enable=false — see docker-compose.yml's kafka service).
#
# Deliberately just kafka-topics.sh calls driven by a plain text manifest, no compose- or
# container-specific assumptions beyond the bootstrap address — so this script and topics.conf can
# move to real deployment infrastructure later (Terraform, a Helm post-install job, a CI/CD
# pipeline step, ...) without any application-code change.
set -eu

BOOTSTRAP_SERVER="${KAFKA_BOOTSTRAP_SERVER:-kafka:9092}"
MANIFEST="${KAFKA_TOPICS_MANIFEST:-/kafka-topics/topics.conf}"

echo "Provisioning Home Cell Kafka topics on ${BOOTSTRAP_SERVER} from ${MANIFEST}..."

grep -v '^\s*#' "$MANIFEST" | grep -v '^\s*$' | while IFS=: read -r topic partitions replication; do
  echo "  - ${topic} (partitions=${partitions}, replication-factor=${replication})"
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BOOTSTRAP_SERVER" \
    --create --if-not-exists \
    --topic "$topic" \
    --partitions "$partitions" \
    --replication-factor "$replication"
done

echo "Done. Current topics on ${BOOTSTRAP_SERVER}:"
/opt/kafka/bin/kafka-topics.sh --bootstrap-server "$BOOTSTRAP_SERVER" --list
