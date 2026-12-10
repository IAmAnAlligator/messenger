package com.jeannimi.messenger.integration.encryption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jeannimi.messenger.AbstractPostgresIntegrationTest;
import com.jeannimi.messenger.adapter.out.encryption.AesGcmFileEncryptionAdapter;
import com.jeannimi.messenger.adapter.out.encryption.AesGcmKeyRing;
import com.jeannimi.messenger.adapter.out.encryption.EncryptionProperties;
import com.jeannimi.messenger.application.port.out.file.FileEncryptionPort;
import com.jeannimi.messenger.support.TestStorage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(
    properties = {
      "encryption.files.active-key-id=1",
      "encryption.files.keys.1=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
      "app.kafka.enabled=false",
      "spring.kafka.listener.auto-startup=false",
      "spring.datasource.hikari.maximum-pool-size=2",
      "spring.datasource.hikari.minimum-idle=0"
    })
class FileEncryptionIntegrationIT extends AbstractPostgresIntegrationTest {

  private static final Path STORAGE_DIRECTORY =
      TestStorage.createFor(FileEncryptionIntegrationIT.class);

  @Autowired private FileEncryptionPort fileEncryptionPort;

  @Autowired
  @Qualifier("fileKeyRing")
  private AesGcmKeyRing fileKeyRing;

  private byte[] originalContent;

  @BeforeEach
  void setUp() {
    originalContent = "Integration test file content".getBytes(StandardCharsets.UTF_8);
  }

  @DynamicPropertySource
  static void configureDataSource(DynamicPropertyRegistry registry) {
    registerDatabase(registry, "messenger_file_encryption_it");
    registry.add("file.storage.location", () -> STORAGE_DIRECTORY.toString());
  }

  @AfterAll
  static void cleanUpStorage() throws IOException {
    TestStorage.deleteFor(FileEncryptionIntegrationIT.class);
  }

  @Test
  void shouldEncryptOriginalContent() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    assertThat(encrypted).isNotEmpty();
    assertThat(encrypted).isNotEqualTo(originalContent);
    assertThat(containsSequence(encrypted, originalContent)).isFalse();
  }

  private boolean containsSequence(byte[] source, byte[] target) {
    if (target.length == 0 || target.length > source.length) {
      return false;
    }

    for (int i = 0; i <= source.length - target.length; i++) {
      if (Arrays.equals(Arrays.copyOfRange(source, i, i + target.length), target)) {
        return true;
      }
    }

    return false;
  }

  @Test
  void shouldDecryptWithCorrectKey() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    byte[] decrypted = fileEncryptionPort.decrypt(encrypted);

    assertThat(decrypted).isEqualTo(originalContent);
  }

  @Test
  void shouldNotDecryptWithWrongKey() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    byte[] wrongKey = Base64.getDecoder().decode("YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=");

    AesGcmKeyRing wrongKeyRing =
        new AesGcmKeyRing(
            new EncryptionProperties.KeyRing(
                1, java.util.Map.of(1, Base64.getEncoder().encodeToString(wrongKey))));

    AesGcmFileEncryptionAdapter wrongAdapter = new AesGcmFileEncryptionAdapter(wrongKeyRing);

    assertThatThrownBy(() -> wrongAdapter.decrypt(encrypted)).isInstanceOf(RuntimeException.class);
  }

  @Test
  void shouldDetectModifiedEncryptedContent() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    byte[] modified = Arrays.copyOf(encrypted, encrypted.length);
    modified[modified.length - 1] ^= 1;

    assertThatThrownBy(() -> fileEncryptionPort.decrypt(modified))
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  void shouldGenerateDifferentEncryptedContentForSameInput() {
    byte[] first = fileEncryptionPort.encrypt(originalContent);
    byte[] second = fileEncryptionPort.encrypt(originalContent);

    assertThat(first).isNotEqualTo(second);

    assertThat(fileEncryptionPort.decrypt(first)).isEqualTo(originalContent);
    assertThat(fileEncryptionPort.decrypt(second)).isEqualTo(originalContent);
  }

  @Test
  void shouldEncryptAndDecryptEmptyContent() {
    byte[] emptyContent = new byte[0];

    byte[] encrypted = fileEncryptionPort.encrypt(emptyContent);
    byte[] decrypted = fileEncryptionPort.decrypt(encrypted);

    assertThat(encrypted).isNotEmpty();
    assertThat(decrypted).isEmpty();
  }

  @Test
  void shouldEncryptAndDecryptBinaryContent() {
    byte[] binaryContent = {0, 1, 2, 3, -1, -2, -3, 127, -128, 42};

    byte[] encrypted = fileEncryptionPort.encrypt(binaryContent);
    byte[] decrypted = fileEncryptionPort.decrypt(encrypted);

    assertThat(decrypted).isEqualTo(binaryContent);
  }

  @Test
  void shouldRejectTruncatedEncryptedContent() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    byte[] truncated = Arrays.copyOf(encrypted, 10);

    assertThatThrownBy(() -> fileEncryptionPort.decrypt(truncated))
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  void shouldRejectUnknownKeyId() {
    byte[] encrypted = fileEncryptionPort.encrypt(originalContent);

    // Format: version (1 byte), key ID (1 byte), IV (12 bytes), ciphertext.
    byte[] modified = Arrays.copyOf(encrypted, encrypted.length);
    modified[1] = (byte) 255;

    assertThatThrownBy(() -> fileEncryptionPort.decrypt(modified))
        .isInstanceOf(RuntimeException.class);
  }

  @Test
  void shouldEncryptAndDecryptLargeContent() {
    byte[] largeContent = new byte[1024 * 1024];

    new java.security.SecureRandom().nextBytes(largeContent);

    byte[] encrypted = fileEncryptionPort.encrypt(largeContent);
    byte[] decrypted = fileEncryptionPort.decrypt(encrypted);

    assertThat(decrypted).isEqualTo(largeContent);
  }

  @Test
  void shouldStoreOnlyFileMetadataInDatabase() {
    Set<String> columns =
        jdbcTemplate
            .queryForList(
                """
                SELECT column_name
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'file_attachments'
                """,
                String.class)
            .stream()
            .collect(Collectors.toSet());

    assertThat(columns)
        .containsExactlyInAnyOrder(
            "id",
            "original_file_name",
            "storage_file_name",
            "content_type",
            "size",
            "thumbnail_content_type",
            "created_at");

    assertThat(columns)
        .doesNotContain(
            "content", "file_content", "file_data", "encrypted_content", "binary_content");
  }

  @Test
  void shouldNotHavePlaintextFileContentInDatabaseSchema() {
    Boolean hasContentColumn =
        jdbcTemplate.queryForObject(
            """
            SELECT EXISTS (
                SELECT 1
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'file_attachments'
                  AND column_name IN (
                      'content',
                      'file_content',
                      'file_data',
                      'binary_content'
                  )
            )
            """,
            Boolean.class);

    assertThat(hasContentColumn).isFalse();
  }
}
