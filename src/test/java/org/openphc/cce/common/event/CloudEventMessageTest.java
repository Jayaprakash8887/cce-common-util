package org.openphc.cce.common.event;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CloudEventMessageTest {

    private static ObjectMapper objectMapper;

    @BeforeAll
    static void initMapper() {
        objectMapper = JsonMapper.builderWithJackson2Defaults().build();
    }

    // ── CloudEventMessage tests ──

    @Test
    void serialize_cloudEvent_allFieldsPresent() throws Exception {
        CloudEventMessage msg = CloudEventMessage.builder()
                .id("evt-001")
                .source("ebuzima")
                .type("Observation")
                .specversion("1.0")
                .subject("260225-0002-5501")
                .time(OffsetDateTime.of(2026, 3, 15, 10, 30, 0, 0, ZoneOffset.UTC))
                .datacontenttype("application/fhir+json")
                .correlationid("corr-abc-123")
                .sourceeventid("lab-evt-789")
                .facilityid("0002")
                .facilityname("Kigali South Health Post")
                .data(objectMapper.valueToTree(Map.of("resourceType", "Observation", "status", "final")))
                .build();

        String json = objectMapper.writeValueAsString(msg);
        JsonNode node = objectMapper.readTree(json);

        assertEquals("evt-001", node.get("id").asString());
        assertEquals("ebuzima", node.get("source").asString());
        assertEquals("Observation", node.get("type").asString());
        assertEquals("1.0", node.get("specversion").asString());
        assertEquals("260225-0002-5501", node.get("subject").asString());
        assertEquals("application/fhir+json", node.get("datacontenttype").asString());
        assertEquals("corr-abc-123", node.get("correlationid").asString());
        assertEquals("lab-evt-789", node.get("sourceeventid").asString());
        assertEquals("0002", node.get("facilityid").asString());
        assertEquals("Kigali South Health Post", node.get("facilityname").asString());
        assertEquals("Observation", node.get("data").get("resourceType").asString());
    }

    @Test
    void serialize_cloudEvent_nullFieldsOmitted() throws Exception {
        CloudEventMessage msg = CloudEventMessage.builder()
                .id("evt-002")
                .source("rhie-mediator")
                .type("Encounter")
                .specversion("1.0")
                .subject("patient-123")
                .time(OffsetDateTime.now(ZoneOffset.UTC))
                .datacontenttype("application/fhir+json")
                .correlationid("corr-xyz")
                .data(objectMapper.valueToTree(Map.of("resourceType", "Encounter")))
                .build();

        String json = objectMapper.writeValueAsString(msg);
        JsonNode node = objectMapper.readTree(json);

        // Null extension fields should be absent (NON_NULL)
        assertFalse(node.has("sourceeventid"));
        assertFalse(node.has("protocolinstanceid"));
        assertFalse(node.has("protocoldefinitionid"));
        assertFalse(node.has("actionid"));
        assertFalse(node.has("facilityid"));
        assertFalse(node.has("facilityname"));
    }

    @Test
    void deserialize_cloudEvent_roundTrip() throws Exception {
        String json = """
                {
                  "id": "evt-003",
                  "source": "ebuzima",
                  "type": "Observation",
                  "specversion": "1.0",
                  "subject": "patient-456",
                  "time": "2026-03-15T10:30:00Z",
                  "datacontenttype": "application/fhir+json",
                  "correlationid": "corr-round-trip",
                  "actionid": "blood-pressure-check",
                  "facilityid": "0003",
                  "facilityname": "Kacyiru Health Center",
                  "data": {
                    "resourceType": "Observation",
                    "code": { "coding": [{ "system": "http://loinc.org", "code": "85354-9" }] }
                  }
                }
                """;

        CloudEventMessage msg = objectMapper.readValue(json, CloudEventMessage.class);

        assertEquals("evt-003", msg.getId());
        assertEquals("ebuzima", msg.getSource());
        assertEquals("Observation", msg.getType());
        assertEquals("1.0", msg.getSpecversion());
        assertEquals("patient-456", msg.getSubject());
        assertEquals("application/fhir+json", msg.getDatacontenttype());
        assertEquals("corr-round-trip", msg.getCorrelationid());
        assertEquals("blood-pressure-check", msg.getActionid());
        assertEquals("0003", msg.getFacilityid());
        assertEquals("Kacyiru Health Center", msg.getFacilityname());
        assertNull(msg.getProtocolinstanceid());
        assertNull(msg.getProtocoldefinitionid());
        assertNull(msg.getSourceeventid());
        assertNotNull(msg.getData());
        assertEquals("Observation", msg.getData().get("resourceType").asString());
    }

    @Test
    void deserialize_cloudEvent_lowercaseFieldNames() throws Exception {
        // Verifies that CloudEvents spec lowercase field names are preserved
        String json = """
                {
                  "id": "evt-004",
                  "source": "src",
                  "type": "Encounter",
                  "specversion": "1.0",
                  "subject": "patient-789",
                  "time": "2026-03-15T10:30:00Z",
                  "datacontenttype": "application/json",
                  "correlationid": "corr-lower",
                  "protocolinstanceid": "550e8400-e29b-41d4-a716-446655440001",
                  "protocoldefinitionid": "660e8400-e29b-41d4-a716-446655440002",
                  "data": { "status": "active" }
                }
                """;

        CloudEventMessage msg = objectMapper.readValue(json, CloudEventMessage.class);

        assertEquals("550e8400-e29b-41d4-a716-446655440001", msg.getProtocolinstanceid());
        assertEquals("660e8400-e29b-41d4-a716-446655440002", msg.getProtocoldefinitionid());
    }

    // ── IntelligenceTriggerEvent tests ──

    @Test
    void serialize_intelligenceTrigger_allFields() throws Exception {
        UUID id = UUID.randomUUID();
        UUID ieId = UUID.randomUUID();
        UUID adId = UUID.randomUUID();
        UUID pdId = UUID.randomUUID();

        IntelligenceTriggerEvent event = IntelligenceTriggerEvent.builder()
                .id(id)
                .subject("260225-0002-5501")
                .intelligenceEventId(ieId)
                .actionDefinitionId(adId)
                .protocolDefinitionId(pdId)
                .actionType("CommunicationRequest")
                .severity("HIGH")
                .intelligenceDestination("supervisor")
                .stepStatus("not-started")

                .slaStatus("overdue")
                .actionId("viral-load-check")
                .protocolCanonical("http://example.org/PlanDefinition/hiv-treatment|1.0")
                .detectedAt(OffsetDateTime.of(2026, 3, 25, 0, 0, 5, 0, ZoneOffset.UTC))
                .build();

        String json = objectMapper.writeValueAsString(event);
        JsonNode node = objectMapper.readTree(json);

        assertEquals(id.toString(), node.get("id").asString());
        assertEquals("260225-0002-5501", node.get("subject").asString());
        assertEquals(ieId.toString(), node.get("intelligenceEventId").asString());
        assertEquals(adId.toString(), node.get("actionDefinitionId").asString());
        assertEquals(pdId.toString(), node.get("protocolDefinitionId").asString());
        assertEquals("CommunicationRequest", node.get("actionType").asString());
        assertEquals("HIGH", node.get("severity").asString());
        assertEquals("supervisor", node.get("intelligenceDestination").asString());
        assertEquals("not-started", node.get("stepStatus").asString());
        assertEquals("overdue", node.get("slaStatus").asString());
        assertEquals("viral-load-check", node.get("actionId").asString());
        assertEquals("http://example.org/PlanDefinition/hiv-treatment|1.0", node.get("protocolCanonical").asString());
        assertFalse(node.has("type"));
        assertFalse(node.has("metadata"));
    }

    @Test
    void serialize_intelligenceTrigger_nullFieldsOmitted() throws Exception {
        IntelligenceTriggerEvent event = IntelligenceTriggerEvent.builder()
                .id(UUID.randomUUID())
                .subject("patient-100")
                .intelligenceEventId(UUID.randomUUID())
                .actionType("Task")
                .stepStatus("not-started")

                .slaStatus("missed")
                .actionId("lab-check")
                .detectedAt(OffsetDateTime.now(ZoneOffset.UTC))
                .build();

        String json = objectMapper.writeValueAsString(event);
        JsonNode node = objectMapper.readTree(json);

        // Null fields should be absent
        assertFalse(node.has("protocolCanonical"));
        assertFalse(node.has("severity"));
        assertFalse(node.has("intelligenceDestination"));
        assertFalse(node.has("actionDefinitionId"));
        assertFalse(node.has("protocolDefinitionId"));
        assertFalse(node.has("metadata"));
    }

    @Test
    void deserialize_intelligenceTrigger_roundTrip() throws Exception {
        String json = """
                {
                  "id": "880e8400-e29b-41d4-a716-446655440099",
                  "subject": "260225-0002-5501",
                  "intelligenceEventId": "990e8400-e29b-41d4-a716-446655440010",
                  "actionDefinitionId": "aad00001-0001-0001-0001-000000000001",
                  "protocolDefinitionId": "660e8400-e29b-41d4-a716-446655440001",
                  "actionType": "CommunicationRequest",
                  "severity": "HIGH",
                  "intelligenceDestination": "supervisor",
                  "stepStatus": "not-started",
                  "slaStatus": "overdue",
                  "actionId": "bp-check",
                  "protocolCanonical": "http://example.org/pd|1.0",
                  "detectedAt": "2026-03-25T00:00:05Z"
                }
                """;

        IntelligenceTriggerEvent event = objectMapper.readValue(json, IntelligenceTriggerEvent.class);

        assertEquals(UUID.fromString("880e8400-e29b-41d4-a716-446655440099"), event.getId());
        assertEquals("260225-0002-5501", event.getSubject());
        assertEquals(UUID.fromString("990e8400-e29b-41d4-a716-446655440010"), event.getIntelligenceEventId());
        assertEquals("CommunicationRequest", event.getActionType());
        assertEquals("HIGH", event.getSeverity());
        assertEquals("supervisor", event.getIntelligenceDestination());
        assertEquals("not-started", event.getStepStatus());
            assertEquals("overdue", event.getSlaStatus());
        assertEquals("bp-check", event.getActionId());
        assertEquals("http://example.org/pd|1.0", event.getProtocolCanonical());
        assertNotNull(event.getDetectedAt());
    }
}
