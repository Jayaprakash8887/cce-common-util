package org.openphc.cce.common.kafka;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Every service reads the messages the others write, and some consumers are on older releases. The
 * bytes must stay the ones Spring Kafka 3 wrote.
 */
class KafkaJsonTest {

    /** Field order and a java.time field are what changed under Jackson 3's defaults. */
    public static class Message {
        public String specversion = "1.0";
        public String id = "evt-1";
        public OffsetDateTime time = OffsetDateTime.of(2026, 4, 1, 10, 30, 15, 123_000_000, ZoneOffset.ofHours(2));
        public String type = "Encounter";
        public Map<String, Object> data = new LinkedHashMap<>(Map.of("zeta", 1));
        public Integer missing;
    }

    /** Exactly what Spring Kafka 3.3's JsonSerializer wrote for {@link Message}. */
    private static final String SPRING_KAFKA_3_BYTES =
            "{\"specversion\":\"1.0\",\"id\":\"evt-1\",\"time\":1775032215.123000000,\"type\":\"Encounter\","
                    + "\"data\":{\"zeta\":1},\"missing\":null}";

    @Test
    void writesTheSameBytesAsSpringKafka3() {
        try (KafkaJsonSerializer<Message> serializer = new KafkaJsonSerializer<>()) {
            byte[] bytes = serializer.serialize("topic", new Message());

            assertEquals(SPRING_KAFKA_3_BYTES, new String(bytes, StandardCharsets.UTF_8));
        }
    }

    @Test
    void readsATimestampWrittenAsANumber() {
        Message message = read(SPRING_KAFKA_3_BYTES);

        assertEquals(Instant.parse("2026-04-01T08:30:15.123Z"), message.time.toInstant());
    }

    @Test
    void readsATimestampWrittenAsAnIsoString() {
        Message message = read("{\"time\":\"2026-04-01T10:30:15.123+02:00\"}");

        assertEquals(Instant.parse("2026-04-01T08:30:15.123Z"), message.time.toInstant());
    }

    @Test
    void ignoresAFieldItDoesNotKnow() {
        Message message = read("{\"id\":\"evt-2\",\"addedLater\":true}");

        assertEquals("evt-2", message.id);
    }

    private static Message read(String json) {
        try (KafkaJsonDeserializer<Message> deserializer = new KafkaJsonDeserializer<>()) {
            deserializer.configure(Map.of(JacksonJsonDeserializer.VALUE_DEFAULT_TYPE, Message.class.getName(),
                    JacksonJsonDeserializer.TRUSTED_PACKAGES, "*"), false);
            return deserializer.deserialize("topic", json.getBytes(StandardCharsets.UTF_8));
        }
    }
}
