package com.jeannimi.messenger.integration.user;

import static org.hamcrest.Matchers.hasSize;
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
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
@AutoConfigureMockMvc
class UserControllerIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY = TestStorage.createFor(UserControllerIT.class);

  private static final String REGISTER_URL = "/api/auth/register";
  private static final String SEARCH_URL = "/api/users/search";

  @Autowired private MockMvc mockMvc;

  @Autowired private ObjectMapper objectMapper;

  @DynamicPropertySource
  static void configureProperties(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_user_controller_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(UserControllerIT.class);
  }

  @BeforeEach
  void setUp() {
    cleanDatabase();
  }

  @Test
  void shouldFindUsersByUsername() throws Exception {
    TestUser current = registerUser("Current User", "current@example.com");
    registerUser("Alice Example", "alice@example.com");
    registerUser("Bob Example", "bob@example.com");

    mockMvc
        .perform(
            get(SEARCH_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(current.accessToken()))
                .param("query", "Alice"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].username").value("Alice Example"));
  }

  @Test
  void shouldFindUsersByHandleWithAtPrefix() throws Exception {
    TestUser current = registerUser("Current User", "current@example.com");
    registerUser("Alice Example", "alice@example.com");

    String handle =
        jdbcTemplate.queryForObject(
            "SELECT handle FROM users WHERE email = ?", String.class, "alice@example.com");

    mockMvc
        .perform(
            get(SEARCH_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(current.accessToken()))
                .param("query", "@" + handle))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].handle").value(handle))
        .andExpect(jsonPath("$[0].username").value("Alice Example"));
  }

  @Test
  void shouldExcludeCurrentUserFromSearchResults() throws Exception {
    TestUser current = registerUser("Alex Current", "current@example.com");
    registerUser("Alex Other", "other@example.com");

    mockMvc
        .perform(
            get(SEARCH_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(current.accessToken()))
                .param("query", "Alex"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(1)))
        .andExpect(jsonPath("$[0].username").value("Alex Other"));
  }

  @Test
  void shouldReturnEmptyListWhenNoUsersFound() throws Exception {
    TestUser current = registerUser("Current User", "current@example.com");

    mockMvc
        .perform(
            get(SEARCH_URL)
                .header(HttpHeaders.AUTHORIZATION, bearer(current.accessToken()))
                .param("query", "NobodyExists"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(0)));
  }

  @Test
  void shouldReturnUnauthorizedWhenSearchingWithoutAuthentication() throws Exception {
    mockMvc.perform(get(SEARCH_URL).param("query", "Alice")).andExpect(status().isUnauthorized());
  }

  private TestUser registerUser(String username, String email) throws Exception {
    String requestBody =
        objectMapper
            .createObjectNode()
            .put("username", username)
            .put("email", email)
            .put("password", "Password123!")
            .toString();

    MvcResult result =
        mockMvc
            .perform(
                post(REGISTER_URL).contentType(MediaType.APPLICATION_JSON).content(requestBody))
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
