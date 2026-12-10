package com.jeannimi.messenger.integration.notification;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Base64;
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
class WebPushSubscriptionIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(WebPushSubscriptionIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String SUBSCRIPTIONS_URL = "/api/notifications/push/subscriptions";

  private static final String PASSWORD = "Password123!";

  private static final String ENDPOINT = "https://push.example.com/subscription/user-one";

  private static final String OTHER_ENDPOINT = "https://push.example.com/subscription/user-two";

  // Uncompressed P-256 generator point, encoded as Base64 URL without padding.
  private static final String P256DH =
      "BxfR0fLhLEJH+Lzm5WOkQPJ3A32BLesz oPS hOV2JisJkT+NC4v4af5uO5+tKfA+eFi vOM1drMV7Oy7ZAYjc/0X8=";

  private static final String AUTH =
      Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[16]);

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_web_push_subscription_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(WebPushSubscriptionIT.class);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @Test
  void shouldCreatePushSubscription() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    mockMvc
        .perform(
            post(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(subscriptionRequest(ENDPOINT)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").exists())
        .andExpect(jsonPath("$.endpoint").value(ENDPOINT))
        .andExpect(jsonPath("$.createdAt").exists());
  }

  @Test
  void shouldGetUserPushSubscriptions() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    createSubscription(user, ENDPOINT);
    createSubscription(user, OTHER_ENDPOINT);

    mockMvc
        .perform(
            get(SUBSCRIPTIONS_URL).header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)))
        .andExpect(
            jsonPath("$[*].endpoint")
                .value(org.hamcrest.Matchers.containsInAnyOrder(ENDPOINT, OTHER_ENDPOINT)));
  }

  @Test
  void shouldReturnEmptyListWhenUserHasNoSubscriptions() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    mockMvc
        .perform(
            get(SUBSCRIPTIONS_URL).header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void shouldDeletePushSubscription() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    createSubscription(user, ENDPOINT);

    mockMvc
        .perform(
            delete(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .param("endpoint", ENDPOINT))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get(SUBSCRIPTIONS_URL).header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void shouldNotDeleteAnotherUsersSubscription() throws Exception {
    TestUser firstUser = registerUser("User One", "user1@example.com");
    TestUser secondUser = registerUser("User Two", "user2@example.com");

    createSubscription(firstUser, ENDPOINT);

    mockMvc
        .perform(
            delete(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(secondUser.accessToken()))
                .param("endpoint", ENDPOINT))
        .andExpect(status().isNoContent());

    mockMvc
        .perform(
            get(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(firstUser.accessToken())))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].endpoint").value(ENDPOINT));
  }

  @Test
  void shouldReturnUnauthorizedWhenGettingSubscriptionsWithoutAuthentication() throws Exception {

    mockMvc.perform(get(SUBSCRIPTIONS_URL)).andExpect(status().isUnauthorized());
  }

  @Test
  void shouldReturnBadRequestWhenSubscriptionRequestIsInvalid() throws Exception {
    TestUser user = registerUser("User One", "user1@example.com");

    mockMvc
        .perform(
            post(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "endpoint": "",
                      "p256dh": "",
                      "auth": ""
                    }
                    """))
        .andExpect(status().isBadRequest());
  }

  private void createSubscription(TestUser user, String endpoint) throws Exception {
    mockMvc
        .perform(
            post(SUBSCRIPTIONS_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(user.accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .content(subscriptionRequest(endpoint)))
        .andExpect(status().isCreated());
  }

  private String subscriptionRequest(String endpoint) throws Exception {
    return objectMapper
        .createObjectNode()
        .put("endpoint", endpoint)
        .put("p256dh", P256DH)
        .put("auth", AUTH)
        .toString();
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
