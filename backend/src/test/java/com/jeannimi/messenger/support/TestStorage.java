package com.jeannimi.messenger.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class TestStorage {

  private static final ConcurrentMap<Class<?>, Path> DIRECTORIES = new ConcurrentHashMap<>();

  private TestStorage() {}

  public static Path createFor(Class<?> testClass) {
    return DIRECTORIES.computeIfAbsent(
        testClass,
        key -> {
          try {
            return Files.createTempDirectory("messenger-" + key.getSimpleName() + "-");
          } catch (IOException e) {
            throw new IllegalStateException(
                "Could not create temporary storage for " + key.getSimpleName(), e);
          }
        });
  }

  public static void deleteFor(Class<?> testClass) throws IOException {
    Path directory = DIRECTORIES.remove(testClass);

    if (directory == null || !Files.exists(directory)) {
      return;
    }

    try (var paths = Files.walk(directory)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }
}
