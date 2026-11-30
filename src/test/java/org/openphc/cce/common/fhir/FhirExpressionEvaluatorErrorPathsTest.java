package org.openphc.cce.common.fhir;

import tools.jackson.databind.json.JsonMapper;
import ca.uhn.fhir.context.FhirContext;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Error- and edge-path unit tests for {@link FhirExpressionEvaluator} — the fail-soft branches
 * (evaluation errors resolve to {@code false}) and the non-boolean FHIRPath truthiness rule. These
 * complement the happy-path cases in {@link FhirExpressionEvaluatorTest}.
 */
class FhirExpressionEvaluatorErrorPathsTest {

    private static final String PATIENT_JSON =
            "{\"resourceType\":\"Patient\",\"id\":\"p1\",\"gender\":\"female\"}";

    private FhirContext fhirContext;
    private ObjectMapper objectMapper;
    private FhirExpressionEvaluator service;

    @BeforeEach
    void setUp() {
        fhirContext = FhirContext.forR4();
        objectMapper = JsonMapper.builderWithJackson2Defaults().build();
        service = new FhirExpressionEvaluator(fhirContext);
    }

    private JsonNode patient() {
        try {
            return objectMapper.readTree(PATIENT_JSON);
        } catch (JacksonException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void jsonLogic_whenExpressionIsInvalidJson_returnsFalse() {
        // parseJsonValue throws inside computeIfAbsent → swallowed → false.
        assertFalse(service.evaluate("text/jsonlogic", "not-valid-json {", objectMapper.valueToTree(Map.of())));
    }

    @Test
    void jsonLogic_whenEventIsNotAJsonObject_returnsFalse() {
        // toJsonObject reads an object; an array fails there → swallowed → false.
        assertFalse(service.evaluate("text/jsonlogic", "{\"==\":[1,1]}", objectMapper.valueToTree(List.of(1))));
    }

    @Test
    void fhirPath_whenResultEmpty_returnsFalse() {
        // birthDate is absent on the patient → empty result list → false.
        assertFalse(service.evaluate("text/fhirpath", "Patient.birthDate", patient()));
    }

    @Test
    void fhirPath_whenNonBooleanResult_returnsTrue() {
        // gender resolves to a non-empty, non-boolean element → treated as truthy.
        assertTrue(service.evaluate("text/fhirpath", "Patient.gender", patient()));
    }

    @Test
    void fhirPath_whenExpressionInvalid_returnsFalse() {
        assertFalse(service.evaluate("text/fhirpath", "@@@ not valid fhirpath (((", patient()));
    }
}
