package com.jeannimi.messenger.integration.notification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
    properties = {
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "file-storage.cleanup.enabled=false",
      "spring.mail.host=localhost",
      "spring.mail.port=1025",
      "spring.mail.username=test",
      "spring.mail.password=test",
      "app.mail.from=test@example.com",
      "app.frontend-url=http://localhost:5173",
      "app.auth.cookie.secure=false",
      "security.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "security.access-expiration=900000",
      "security.refresh-expiration=2592000000",
      "encryption.messages.active-key-id=1",
      "encryption.messages.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "encryption.files.active-key-id=1",
      "encryption.files.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "app.web-push.enabled=false",
      "app.notification.outbox.enabled=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureMockMvc
class NotificationControllersIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(NotificationControllersIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String SETTINGS_URL = "/api/notifications/settings";
  private static final String SUBSCRIPTIONS_URL = "/api/notifications/push/subscriptions";

  private static final String PASSWORD = "Password123!";

  private static final String P256DH = "BEljZ0YxQ2FzZV9wdXNoX3B1YmxpY19rZXlfZXhhbXBsZV9kYXRh";

  private static final String AUTH = "dGVzdF9hdXRoX2tleQ";

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_notification_controllers_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(NotificationControllersIT.class);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @Test
  void shouldGetDefaultNotificationSettings() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    mockMvc
        .perform(get(SETTINGS_URL).header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.webPushPrivateChatsEnabled").value(false))
        .andExpect(jsonPath("$.webPushGroupChatsEnabled").value(false))
        .andExpect(jsonPath("$.emailPrivateChatsEnabled").value(false))
        .andExpect(jsonPath("$.emailGroupChatsEnabled").value(false))
        .andExpect(jsonPath("$.createdAt").exists())
        .andExpect(jsonPath("$.updatedAt").exists());
  }

  @Test
  void shouldUpdateNotificationSettings() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    String request =
        """
        {
          "webPushPrivateChatsEnabled": true,
          "webPushGroupChatsEnabled": true,
          "emailPrivateChatsEnabled": true,
          "emailGroupChatsEnabled": false
        }
        """;

    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.webPushPrivateChatsEnabled").value(true))
        .andExpect(jsonPath("$.webPushGroupChatsEnabled").value(true))
        .andExpect(jsonPath("$.emailPrivateChatsEnabled").value(true))
        .andExpect(jsonPath("$.emailGroupChatsEnabled").value(false));
  }

  @Test
  void shouldKeepEmailSettingsIndependentFromWebPushSettings() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    String webPushRequest =
        """
        {
          "webPushPrivateChatsEnabled": true,
          "webPushGroupChatsEnabled": true
        }
        """;

    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(webPushRequest))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.webPushPrivateChatsEnabled").value(true))
        .andExpect(jsonPath("$.webPushGroupChatsEnabled").value(true))
        .andExpect(jsonPath("$.emailPrivateChatsEnabled").value(false))
        .andExpect(jsonPath("$.emailGroupChatsEnabled").value(false));

    String emailRequest =
        """
        {
          "emailPrivateChatsEnabled": true,
          "emailGroupChatsEnabled": true
        }
        """;

    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(emailRequest))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.webPushPrivateChatsEnabled").value(true))
        .andExpect(jsonPath("$.webPushGroupChatsEnabled").value(true))
        .andExpect(jsonPath("$.emailPrivateChatsEnabled").value(true))
        .andExpect(jsonPath("$.emailGroupChatsEnabled").value(true));
  }

  @Test
  void shouldCreatePushSubscription() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    String request =
        """
        {
          "endpoint": "https://push.example.com/subscription/123",
          "p256dh": "%s",
          "auth": "%s"
        }
        """
            .formatted(P256DH, AUTH);

    mockMvc
        .perform(
            post(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
        .andExpect(status().isCreated());
  }

  @Test
  void shouldDeletePushSubscription() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    String endpoint = "https://push.example.com/subscription/123";

    String request =
        """
        {
          "endpoint": "%s",
          "p256dh": "%s",
          "auth": "%s"
        }
        """
            .formatted(endpoint, P256DH, AUTH);

    mockMvc
        .perform(
            post(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            delete(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .param("endpoint", endpoint))
        .andExpect(status().isNoContent());
  }

  @Test
  void shouldNotChangeAnotherUsersNotificationSettings() throws Exception {
    TestUser firstUser = registerUser("User One", "user1@example.com");
    TestUser secondUser = registerUser("User Two", "user2@example.com");

    String request =
        """
        {
          "webPushPrivateChatsEnabled": true,
          "webPushGroupChatsEnabled": true,
          "emailPrivateChatsEnabled": true,
          "emailGroupChatsEnabled": true
        }
        """;

    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(firstUser.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
        .andExpect(status().isOk());

    mockMvc
        .perform(
            get(SETTINGS_URL).header(HttpHeaders.AUTHORIZATION, bearer(secondUser.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.webPushPrivateChatsEnabled").value(false))
        .andExpect(jsonPath("$.webPushGroupChatsEnabled").value(false))
        .andExpect(jsonPath("$.emailPrivateChatsEnabled").value(false))
        .andExpect(jsonPath("$.emailGroupChatsEnabled").value(false));
  }

  @Test
  void shouldRejectEmptyNotificationSettingsUpdate() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    mockMvc
        .perform(
            patch(SETTINGS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isBadRequest());
  }

  private TestUser registerUser(String username, String email) throws Exception {
    String request =
        objectMapper
            .createObjectNode()
            .put("username", username)
            .put("email", email)
            .put("password", PASSWORD)
            .toString();

    MvcResult result =
        mockMvc
            .perform(post(REGISTER_URL).contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isCreated())
            .andReturn();

    JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());

    return new TestUser(response.get("accessToken").asText());
  }

  private String bearer(String accessToken) {
    return "Bearer " + accessToken;
  }

  private record TestUser(String accessToken) {}
}
