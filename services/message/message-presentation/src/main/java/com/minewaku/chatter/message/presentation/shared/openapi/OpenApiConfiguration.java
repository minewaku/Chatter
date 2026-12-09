package com.minewaku.chatter.message.presentation.shared.openapi;

import com.minewaku.chatter.message.presentation.shared.error.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API documentation: title, the bearer scheme (required by every operation), the shared error schema, and a default
 * error response on each operation. Served at {@code /v3/api-docs}; the frontend generates its types from it.
 */
@Configuration
public class OpenApiConfiguration {

    public static final String BEARER_SCHEME = "bearerAuth";

    @Bean
    OpenAPI messageOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Message API")
                        .version("v1")
                        .description("Guilds, channels, invites, members, bans, messages, attachments, typing and presence. Live events arrive over the WebSocket at /api/v1/ws."))
                .components(new Components()
                        .addSecuritySchemes(
                                BEARER_SCHEME,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    /** Every non-success response carries {@link ApiError}; it is documented once as each operation's default. */
    @Bean
    OpenApiCustomizer errorSchema() {
        return openApi -> {
            ModelConverters.getInstance()
                    .readAll(ApiError.class)
                    .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> operation
                    .getResponses()
                    .addApiResponse(
                            "default",
                            new ApiResponse()
                                    .description("Error; `code` is the stable machine-readable reason")
                                    .content(new Content()
                                            .addMediaType(
                                                    "application/json",
                                                    new MediaType()
                                                            .schema(new Schema<>()
                                                                    .$ref("#/components/schemas/ApiError")))))));
        };
    }
}
