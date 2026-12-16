package com.fuzis.railbooking.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SwaggerCorsConfiguration implements WebMvcConfigurer {
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/v3/api-docs/**")
            .allowedOrigins("http://localhost:8099", "http://127.0.0.1:8099")
            .allowedMethods("GET", "OPTIONS")
            .allowedHeaders("Authorization", "Content-Type", "Accept");
        registry.addMapping("/v3/api-docs.yaml")
            .allowedOrigins("http://localhost:8099", "http://127.0.0.1:8099")
            .allowedMethods("GET", "OPTIONS")
            .allowedHeaders("Authorization", "Content-Type", "Accept");
    }
}
