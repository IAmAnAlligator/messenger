package com.jeannimi.messenger.adapter.out.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jeannimi.messenger.domain.user.Handle;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RandomHandleGeneratorTest {

  private static final Pattern VALID_HANDLE_PATTERN =
      Pattern.compile("[a-z0-9]{" + Handle.HANDLE_LENGTH + "}");

  private RandomHandleGenerator generator;

  @BeforeEach
  void setUp() {
    generator = new RandomHandleGenerator();
  }

  @Test
  void shouldGenerateNonNullHandle() {
    Handle handle = generator.generate();

    assertNotNull(handle);
  }

  @Test
  void shouldGenerateHandleWithCorrectLength() {
    Handle handle = generator.generate();

    assertEquals(Handle.HANDLE_LENGTH, handle.getValue().length());
  }

  @Test
  void shouldGenerateHandleContainingOnlyAllowedCharacters() {
    Handle handle = generator.generate();

    assertTrue(
        VALID_HANDLE_PATTERN.matcher(handle.getValue()).matches(),
        "Handle must contain only lowercase letters and digits");
  }

  @Test
  void shouldGenerateDifferentHandles() {
    int count = 100;
    Set<String> handles = new HashSet<>();

    for (int i = 0; i < count; i++) {
      handles.add(generator.generate().getValue());
    }

    assertTrue(handles.size() > 1, "Generator should produce different handles");
  }

  @Test
  void shouldGenerateValidHandlesForMultipleInvocations() {
    for (int i = 0; i < 100; i++) {
      Handle handle = generator.generate();

      assertNotNull(handle);
      assertTrue(VALID_HANDLE_PATTERN.matcher(handle.getValue()).matches());
    }
  }
}
