package com.example.thrivya.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the Jackson 2 ObjectMapper used by existing application services.
 *
 * Spring Boot 4 auto-configures Jackson 3 (tools.jackson.*) for its HTTP
 * message conversion. A few THRIVYA services still use Jackson 2
 * (com.fasterxml.jackson.*), so they need an explicitly registered bean.
 */
@Configuration
public class Jackson2ObjectMapperConfig {

    @Bean
    public ObjectMapper jackson2ObjectMapper() {
        return new ObjectMapper();
    }
}
