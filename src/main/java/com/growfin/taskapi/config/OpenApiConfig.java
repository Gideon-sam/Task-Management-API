package com.growfin.taskapi.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Title and description shown at the top of Swagger UI (/swagger-ui.html).
 * The endpoints themselves are discovered automatically from the controllers.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI taskApiOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Task Management API")
                .version("v1")
                .description("""
                        REST API for users and their tasks (Mini Project 1).

                        * Tasks can be searched by `status`, `priority`, `userId` and title text (`search`).
                        * Every error has the same JSON shape with an `errorCode` and a `requestId`.
                        * PUT requests must send the `version` from the last GET (optimistic locking); \
                        a stale version returns 409.
                        """));
    }
}
