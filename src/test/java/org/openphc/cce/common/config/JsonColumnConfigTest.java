package org.openphc.cce.common.config;

import org.hibernate.cfg.MappingSettings;
import org.hibernate.type.format.jackson.Jackson3JsonFormatMapper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The JSON columns hold protocol definitions, deviations and intelligence logs. They are written with
 * Jackson 3's defaults, and a row written before the move to Jackson 3 must still read back.
 */
class JsonColumnConfigTest {

    private final Jackson3JsonFormatMapper columns = configuredMapper();

    private static Jackson3JsonFormatMapper configuredMapper() {
        Map<String, Object> properties = new HashMap<>();
        new JsonColumnConfig().jsonColumnsUseJackson3().customize(properties);
        return (Jackson3JsonFormatMapper) properties.get(MappingSettings.JSON_FORMAT_MAPPER);
    }

    @Test
    void hibernateIsPointedAtTheJackson3Mapper() {
        Map<String, Object> properties = new HashMap<>();

        new JsonColumnConfig().jsonColumnsUseJackson3().customize(properties);

        assertInstanceOf(Jackson3JsonFormatMapper.class, properties.get(MappingSettings.JSON_FORMAT_MAPPER));
    }

    @Test
    void aJsonNodeColumnRoundTrips() {
        String stored = "{\"resourceType\":\"Encounter\",\"count\":2,\"codes\":[\"a\",\"b\"]}";

        JsonNode node = columns.fromString(stored, JsonNode.class);

        assertEquals("Encounter", node.get("resourceType").asString());
        assertEquals(2, node.get("count").asInt());
        assertEquals(stored, columns.toString(node, JsonNode.class));
    }

    /** A column mapped to a plain class. */
    public static class Row {
        public String zeta;
        public String alpha;
    }

    @Test
    void aPlainColumnIsWrittenWithJackson3sDefaultsAndAnOldRowStillReads() {
        Row row = new Row();
        row.zeta = "z";
        row.alpha = "a";

        // Jackson 3 sorts the fields of a class A-Z.
        assertEquals("{\"alpha\":\"a\",\"zeta\":\"z\"}", columns.toString(row, Row.class));

        // A row written before, in declaration order and with a field the class no longer has.
        Row old = columns.fromString("{\"zeta\":\"z\",\"alpha\":\"a\",\"removed\":1}", Row.class);
        assertEquals("z", old.zeta);
        assertEquals("a", old.alpha);
    }

    @Test
    void aListColumnRoundTrips() {
        List<?> list = columns.fromString("[\"x\",\"y\"]", List.class);

        assertEquals(List.of("x", "y"), list);
    }
}
