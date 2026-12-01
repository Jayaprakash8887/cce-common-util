package org.openphc.cce.common.config;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.FhirVersionEnum;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * These beans are shared by every service, so their configuration is a contract of this library:
 * a FHIR context on the wrong version would change every service at once.
 */
class SharedConfigTest {

    @Test
    void fhirContextIsR4() {
        FhirContext context = new FhirConfig().fhirContext();

        assertEquals(FhirVersionEnum.R4, context.getVersion().getVersion());
    }

    @Test
    void kafkaRetryDefaultsAreUsableWithoutConfiguration() {
        KafkaRetryProperties properties = new KafkaRetryProperties();

        assertEquals(3, properties.getMaxAttempts());
        assertEquals(1000, properties.getBackoffIntervalMs());

        properties.setMaxAttempts(5);
        properties.setBackoffIntervalMs(2000);
        assertEquals(5, properties.getMaxAttempts());
        assertEquals(2000, properties.getBackoffIntervalMs());
    }
}
