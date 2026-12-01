package org.openphc.cce.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class AppConfig {

    /**
     * The one JSON mapper every service uses, for its REST bodies and its own reads and writes.
     *
     * <p>A {@link JsonMapper} rather than an {@code ObjectMapper}: Spring Boot 4 only steps back from
     * its own mapper when it finds a {@code JsonMapper} bean, so declaring an {@code ObjectMapper}
     * would leave two in the context.
     *
     * <p>Built with {@code builderWithJackson2Defaults()}, the JSON settings used before Jackson 3, so
     * the move to Jackson 3 changes nothing on the wire —
     * Jackson 3 otherwise sorts properties alphabetically and rejects a null for a primitive.
     * Java time support is built into Jackson 3; it no longer needs a module.
     */
    @Bean
    public JsonMapper objectMapper() {
        return JsonMapper.builderWithJackson2Defaults()
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
