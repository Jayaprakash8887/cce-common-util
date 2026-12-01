package org.openphc.cce.common.event;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The services send Kafka messages with Spring Kafka's own JSON (de)serializers, which use Jackson 3's
 * defaults. Before, Spring Kafka 3's serializer wrote a {@code java.time} field as a number: the
 * {@code detectedAt} of an {@link IntelligenceTriggerEvent}, and the {@code time} of a CloudEvent the
 * Matcher copied to a DLQ. Such messages can still sit on a topic or in a DLQ, so they must still be
 * read. (The collector's CloudEvent {@code time} is a String and was never a number.)
 */
class CloudEventMessageKafkaTest {

    /** A CloudEvent as Spring Kafka 3 wrote it to a DLQ before the move to Jackson 3: the time is a number. */
    private static final String OLD_MESSAGE =
            "{\"id\":\"evt-1\",\"source\":\"emr\",\"type\":\"Encounter\",\"specversion\":\"1.0\","
                    + "\"time\":1775032215.123000000,\"data\":{\"resourceType\":\"Encounter\"}}";

    @Test
    void writesTheTimeAsAnIsoStringAndSortsTheFields() {
        CloudEventMessage message = CloudEventMessage.builder()
                .specversion("1.0").id("evt-1").source("emr").type("Encounter")
                .time(OffsetDateTime.of(2026, 4, 1, 10, 30, 15, 123_000_000, ZoneOffset.ofHours(2)))
                .build();

        try (JacksonJsonSerializer<CloudEventMessage> serializer = new JacksonJsonSerializer<>()) {
            String json = new String(serializer.serialize("topic", message), StandardCharsets.UTF_8);

            assertEquals("{\"id\":\"evt-1\",\"source\":\"emr\",\"specversion\":\"1.0\","
                    + "\"time\":\"2026-04-01T10:30:15.123+02:00\",\"type\":\"Encounter\"}", json);
        }
    }

    @Test
    void readsAnOldMessageWhoseTimeIsANumber() {
        CloudEventMessage message = read(OLD_MESSAGE);

        assertEquals("evt-1", message.getId());
        assertEquals(Instant.parse("2026-04-01T08:30:15.123Z"), message.getTime().toInstant());
        assertEquals("Encounter", message.getData().get("resourceType").asString());
    }

    @Test
    void readsATimeWrittenAsAnIsoString() {
        CloudEventMessage message = read("{\"id\":\"evt-1\",\"time\":\"2026-04-01T10:30:15.123+02:00\"}");

        assertEquals(Instant.parse("2026-04-01T08:30:15.123Z"), message.getTime().toInstant());
    }

    @Test
    void readsAnOldTriggerEventWhoseDetectedAtIsANumber() {
        try (JacksonJsonDeserializer<IntelligenceTriggerEvent> deserializer = new JacksonJsonDeserializer<>()) {
            deserializer.configure(Map.of(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, IntelligenceTriggerEvent.class.getName(),
                    JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"), false);
            IntelligenceTriggerEvent event = deserializer.deserialize("topic",
                    "{\"subject\":\"UPID-1\",\"actionType\":\"ALERT\",\"detectedAt\":1775032215.123000000}"
                            .getBytes(StandardCharsets.UTF_8));

            assertEquals("UPID-1", event.getSubject());
            assertEquals(Instant.parse("2026-04-01T08:30:15.123Z"), event.getDetectedAt().toInstant());
        }
    }

    @Test
    void ignoresAFieldItDoesNotKnow() {
        assertEquals("evt-2", read("{\"id\":\"evt-2\",\"addedLater\":true}").getId());
    }

    private static CloudEventMessage read(String json) {
        try (JacksonJsonDeserializer<CloudEventMessage> deserializer = new JacksonJsonDeserializer<>()) {
            deserializer.configure(Map.of(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, CloudEventMessage.class.getName(),
                    JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"), false);
            return deserializer.deserialize("topic", json.getBytes(StandardCharsets.UTF_8));
        }
    }
}
