package com.jeannimi.messenger.adapter.out.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7GeneratorTest {

  private final UuidV7Generator generator = new UuidV7Generator();

  @Test
  void shouldGenerateUuid() {
    UUID uuid = generator.generate();

    assertNotNull(uuid);
  }

  @Test
  void shouldGenerateUuidV7() {
    UUID uuid = generator.generate();

    assertEquals(7, uuid.version());
  }

  @Test
  void shouldGenerateDifferentUuidsOnEachCall() {
    UUID first = generator.generate();
    UUID second = generator.generate();

    assertNotEquals(first, second);
  }

  @Test
  void shouldGenerateRfcVariantUuid() {
    UUID uuid = generator.generate();

    assertEquals(2, uuid.variant());
  }
}
