package com.jeannimi.messenger.support;

import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

public final class KafkaTestContainer {

  public static final KafkaContainer INSTANCE =
      new KafkaContainer(DockerImageName.parse("apache/kafka:3.8.0"));

  static {
    INSTANCE.start();
  }

  private KafkaTestContainer() {}
}
