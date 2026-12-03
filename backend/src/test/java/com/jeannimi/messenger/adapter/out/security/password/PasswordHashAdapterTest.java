package com.jeannimi.messenger.adapter.out.security.password;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jeannimi.messenger.domain.user.Password;
import com.jeannimi.messenger.domain.user.PasswordHash;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class PasswordHashAdapterTest {

  private static final String RAW_PASSWORD = "StrongPassword123!";
  private static final String ENCODED_PASSWORD = "$2a$10$encodedPasswordHash";

  @Mock private PasswordEncoder passwordEncoder;

  @InjectMocks private PasswordHashAdapter adapter;

  private Password password;
  private PasswordHash passwordHash;

  @BeforeEach
  void setUp() {
    password = new Password(RAW_PASSWORD);
    passwordHash = new PasswordHash(ENCODED_PASSWORD);
  }

  @Test
  void shouldHashPassword() {
    when(passwordEncoder.encode(RAW_PASSWORD)).thenReturn(ENCODED_PASSWORD);

    PasswordHash result = adapter.hash(password);

    assertNotNull(result);
    assertEquals(ENCODED_PASSWORD, result.getValue());

    verify(passwordEncoder).encode(RAW_PASSWORD);
  }

  @Test
  void shouldReturnTrueWhenPasswordMatchesHash() {
    when(passwordEncoder.matches(RAW_PASSWORD, ENCODED_PASSWORD)).thenReturn(true);

    boolean result = adapter.matches(password, passwordHash);

    assertTrue(result);

    verify(passwordEncoder).matches(RAW_PASSWORD, ENCODED_PASSWORD);
  }

  @Test
  void shouldReturnFalseWhenPasswordDoesNotMatchHash() {
    when(passwordEncoder.matches(RAW_PASSWORD, ENCODED_PASSWORD)).thenReturn(false);

    boolean result = adapter.matches(password, passwordHash);

    assertFalse(result);

    verify(passwordEncoder).matches(RAW_PASSWORD, ENCODED_PASSWORD);
  }
}
