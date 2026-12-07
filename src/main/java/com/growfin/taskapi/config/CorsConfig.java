package com.growfin.taskapi.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * CORS (Cross-Origin Resource Sharing) for the React UI.
 * <p>
 * A browser blocks JavaScript on http://localhost:5173 (the React dev server)
 * from calling http://localhost:8081 (this API) unless the API says that
 * origin is allowed. Postman is not a browser, so it never needs this.
 * <p>
 * Only the origins listed in app.cors.allowed-origins are allowed (never "*"),
 * so a random website cannot call the API from a visitor's browser.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;

    public CorsConfig(@Value("${app.cors.allowed-origins}") String[] allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                // Response headers that JavaScript is allowed to read
                .exposedHeaders("Location", "X-Request-Id")
                .maxAge(3600); // the browser may cache the "allowed" answer for 1 hour
    }
}
