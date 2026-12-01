package org.openphc.cce.common.config;

import org.hibernate.cfg.MappingSettings;
import org.hibernate.type.format.jackson.Jackson3JsonFormatMapper;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pins Hibernate to its Jackson 3 mapper ({@link Jackson3JsonFormatMapper}) for every JSON column.
 *
 * <p>Hibernate picks a JSON mapper by what is on the classpath. Pinning it means a new dependency
 * cannot switch the JSON columns to another mapper. The mapper uses Jackson 3's defaults, like the
 * rest of the services. Rows written before read back the same: field order does not matter on read,
 * and unknown fields are ignored.
 */
@Configuration
public class JsonColumnConfig {

    @Bean
    public HibernatePropertiesCustomizer jsonColumnsUseJackson3() {
        return properties -> properties.put(MappingSettings.JSON_FORMAT_MAPPER, new Jackson3JsonFormatMapper(JsonMapper.builder().build()));
    }
}
