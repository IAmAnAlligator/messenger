package com.jeannimi.messenger.adapter.in.web.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

  private static final String SECURITY_SCHEME_NAME = "bearerAuth";

  @Bean
  public OpenAPI messengerOpenAPI() {
    return new OpenAPI()
        .info(
            new Info()
                .title("Messenger API")
                .description("REST API for the Messenger application.")
                .version("1.0.0"))
        .components(
            new Components()
                .addSecuritySchemes(
                    SECURITY_SCHEME_NAME,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Enter the JWT access token.")))
        .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME));
  }

  @Bean
  public GroupedOpenApi authenticationApi() {
    return GroupedOpenApi.builder()
        .group("authentication")
        .displayName("Authentication")
        .pathsToMatch("/api/auth/**")
        .build();
  }

  @Bean
  public GroupedOpenApi usersApi() {
    return GroupedOpenApi.builder()
        .group("users")
        .displayName("Users")
        .pathsToMatch("/api/users/**")
        .build();
  }

  @Bean
  public GroupedOpenApi chatsApi() {
    return GroupedOpenApi.builder()
        .group("chats")
        .displayName("Chats")
        .pathsToMatch("/api/chats/**")
        .pathsToExclude("/api/chats/*/messages/**")
        .build();
  }

  @Bean
  public GroupedOpenApi messagesApi() {
    return GroupedOpenApi.builder()
        .group("messages")
        .displayName("Messages")
        .pathsToMatch("/api/chats/*/messages/**", "/api/private-messages/**")
        .build();
  }

  @Bean
  public GroupedOpenApi notificationsApi() {
    return GroupedOpenApi.builder()
        .group("notifications")
        .displayName("Notifications")
        .pathsToMatch("/api/notifications/**")
        .build();
  }
}
