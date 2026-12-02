package com.jeannimi.messenger.adapter.out.filestorage;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatCode;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.port.out.file.FileEncryptionPort;
import com.jeannimi.messenger.application.port.out.file.StoredFile;
import com.jeannimi.messenger.application.port.out.file.StoredFileInfo;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LocalFileStorageAdapterTest {

  private static final String ORIGINAL_FILE_NAME = "document.txt";
  private static final String STORAGE_FILE_NAME = "stored-file.txt";
  private static final byte[] CONTENT = "Hello, World!".getBytes();

  @TempDir Path tempDir;

  @Mock private FileEncryptionPort fileEncryptionPort;

  private LocalFileStorageAdapter adapter;

  @BeforeEach
  void setUp() {
    adapter = new LocalFileStorageAdapter(tempDir.toString(), fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // STORE
  // ---------------------------------------------------------------------------

  @Test
  void shouldStoreFileAndReturnStoredFile() throws Exception {
    when(fileEncryptionPort.encrypt(any(byte[].class))).thenReturn(CONTENT);

    StoredFile storedFile = adapter.store(new ByteArrayInputStream(CONTENT), ORIGINAL_FILE_NAME);

    assertNotNull(storedFile);
    assertTrue(storedFile.storageFileName().endsWith(".txt"));

    Path storedPath = tempDir.resolve(storedFile.storageFileName());

    assertTrue(Files.exists(storedPath));
    assertArrayEquals(CONTENT, Files.readAllBytes(storedPath));

    verify(fileEncryptionPort).encrypt(CONTENT);
    verifyNoMoreInteractions(fileEncryptionPort);
  }

  @Test
  void shouldStoreFileWithoutExtension() throws Exception {
    when(fileEncryptionPort.encrypt(any(byte[].class))).thenReturn(CONTENT);

    StoredFile storedFile = adapter.store(new ByteArrayInputStream(CONTENT), "document");

    assertNotNull(storedFile);
    assertFalse(storedFile.storageFileName().endsWith(".txt"));
    assertTrue(Files.exists(tempDir.resolve(storedFile.storageFileName())));

    verify(fileEncryptionPort).encrypt(CONTENT);
  }

  @Test
  void shouldStoreFileWhenOriginalFileNameIsNull() throws Exception {
    when(fileEncryptionPort.encrypt(any(byte[].class))).thenReturn(CONTENT);

    StoredFile storedFile = adapter.store(new ByteArrayInputStream(CONTENT), null);

    assertNotNull(storedFile);
    assertTrue(Files.exists(tempDir.resolve(storedFile.storageFileName())));

    verify(fileEncryptionPort).encrypt(CONTENT);
  }

  @Test
  void shouldStoreEmptyFile() throws Exception {
    byte[] emptyContent = new byte[0];

    when(fileEncryptionPort.encrypt(any(byte[].class))).thenReturn(emptyContent);

    StoredFile storedFile =
        adapter.store(new ByteArrayInputStream(emptyContent), ORIGINAL_FILE_NAME);

    assertNotNull(storedFile);
    assertTrue(Files.exists(tempDir.resolve(storedFile.storageFileName())));

    verify(fileEncryptionPort).encrypt(emptyContent);
  }

  @Test
  void shouldThrowExceptionWhenFileExceedsMaximumSize() {
    byte[] oversizedContent = new byte[10 * 1024 * 1024 + 1];

    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.store(new ByteArrayInputStream(oversizedContent), ORIGINAL_FILE_NAME));

    assertEquals("File size exceeds 10 MB", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenEncryptionFails() {
    when(fileEncryptionPort.encrypt(any(byte[].class)))
        .thenThrow(new IllegalStateException("Encryption failed"));

    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.store(new ByteArrayInputStream(CONTENT), ORIGINAL_FILE_NAME));

    assertEquals("Failed to store file", exception.getMessage());

    assertEquals(0, countFiles());

    verify(fileEncryptionPort).encrypt(CONTENT);
  }

  // ---------------------------------------------------------------------------
  // LOAD
  // ---------------------------------------------------------------------------

  @Test
  void shouldLoadAndDecryptFile() throws Exception {
    Files.write(tempDir.resolve(STORAGE_FILE_NAME), CONTENT);

    when(fileEncryptionPort.decrypt(CONTENT)).thenReturn(CONTENT);

    try (InputStream inputStream = adapter.load(STORAGE_FILE_NAME)) {
      assertArrayEquals(CONTENT, inputStream.readAllBytes());
    }

    verify(fileEncryptionPort).decrypt(CONTENT);
    verifyNoMoreInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenLoadingNonExistingFile() {
    FileStorageException exception =
        assertThrows(FileStorageException.class, () -> adapter.load(STORAGE_FILE_NAME));

    assertEquals("Failed to load file", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenStoredFileExceedsMaximumEncryptedSize() throws Exception {

    byte[] oversizedContent = new byte[10 * 1024 * 1024 + 31];

    Files.write(tempDir.resolve(STORAGE_FILE_NAME), oversizedContent);

    FileStorageException exception =
        assertThrows(FileStorageException.class, () -> adapter.load(STORAGE_FILE_NAME));

    assertEquals("Stored file exceeds maximum size", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenDecryptionFails() throws Exception {
    Files.write(tempDir.resolve(STORAGE_FILE_NAME), CONTENT);

    when(fileEncryptionPort.decrypt(CONTENT))
        .thenThrow(new IllegalStateException("Decryption failed"));

    assertThrows(IllegalStateException.class, () -> adapter.load(STORAGE_FILE_NAME));

    verify(fileEncryptionPort).decrypt(CONTENT);
  }

  // ---------------------------------------------------------------------------
  // STORE THUMBNAIL
  // ---------------------------------------------------------------------------

  @Test
  void shouldStoreThumbnail() throws Exception {
    String originalFileName = STORAGE_FILE_NAME;
    byte[] thumbnailContent = "thumbnail".getBytes();
    byte[] encryptedContent = "encrypted-thumbnail".getBytes();

    when(fileEncryptionPort.encrypt(thumbnailContent)).thenReturn(encryptedContent);

    adapter.storeThumbnail(originalFileName, thumbnailContent, ".jpg");

    Path thumbnailPath = tempDir.resolve(originalFileName + ".thumbnail.jpg");

    assertTrue(Files.exists(thumbnailPath));
    assertArrayEquals(encryptedContent, Files.readAllBytes(thumbnailPath));

    verify(fileEncryptionPort).encrypt(thumbnailContent);
    verifyNoMoreInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenThumbnailContentIsNull() {
    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.storeThumbnail(STORAGE_FILE_NAME, null, ".jpg"));

    assertEquals("Thumbnail content is empty", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenThumbnailContentIsEmpty() {
    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.storeThumbnail(STORAGE_FILE_NAME, new byte[0], ".jpg"));

    assertEquals("Thumbnail content is empty", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenThumbnailExtensionIsUnsupported() {
    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.storeThumbnail(STORAGE_FILE_NAME, CONTENT, ".gif"));

    assertEquals("Unsupported thumbnail extension", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenThumbnailAlreadyExists() throws Exception {
    String thumbnailFileName = STORAGE_FILE_NAME + ".thumbnail.jpg";

    Files.write(tempDir.resolve(thumbnailFileName), CONTENT);

    when(fileEncryptionPort.encrypt(CONTENT)).thenReturn(CONTENT);

    FileStorageException exception =
        assertThrows(
            FileStorageException.class,
            () -> adapter.storeThumbnail(STORAGE_FILE_NAME, CONTENT, ".jpg"));

    assertEquals("Thumbnail already exists", exception.getMessage());

    assertArrayEquals(CONTENT, Files.readAllBytes(tempDir.resolve(thumbnailFileName)));

    verify(fileEncryptionPort).encrypt(CONTENT);
  }

  // ---------------------------------------------------------------------------
  // LOAD THUMBNAIL
  // ---------------------------------------------------------------------------

  @Test
  void shouldLoadAndDecryptThumbnail() throws Exception {
    String thumbnailFileName = STORAGE_FILE_NAME + ".thumbnail.png";

    byte[] encryptedContent = "encrypted-thumbnail".getBytes();
    byte[] decryptedContent = "thumbnail".getBytes();

    Files.write(tempDir.resolve(thumbnailFileName), encryptedContent);

    when(fileEncryptionPort.decrypt(encryptedContent)).thenReturn(decryptedContent);

    byte[] result = adapter.loadThumbnail(STORAGE_FILE_NAME, ".png");

    assertArrayEquals(decryptedContent, result);

    verify(fileEncryptionPort).decrypt(encryptedContent);
  }

  @Test
  void shouldThrowExceptionWhenLoadingNonExistingThumbnail() {
    FileStorageException exception =
        assertThrows(
            FileStorageException.class, () -> adapter.loadThumbnail(STORAGE_FILE_NAME, ".jpg"));

    assertEquals("Failed to load thumbnail", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenLoadingThumbnailWithUnsupportedExtension() {
    FileStorageException exception =
        assertThrows(
            FileStorageException.class, () -> adapter.loadThumbnail(STORAGE_FILE_NAME, ".gif"));

    assertEquals("Unsupported thumbnail extension", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // DELETE
  // ---------------------------------------------------------------------------

  @Test
  void shouldDeleteOriginalFileAndThumbnails() throws Exception {
    Files.write(tempDir.resolve(STORAGE_FILE_NAME), CONTENT);

    Files.write(tempDir.resolve(STORAGE_FILE_NAME + ".thumbnail.jpg"), CONTENT);

    Files.write(tempDir.resolve(STORAGE_FILE_NAME + ".thumbnail.png"), CONTENT);

    adapter.delete(STORAGE_FILE_NAME);

    assertFalse(Files.exists(tempDir.resolve(STORAGE_FILE_NAME)));

    assertFalse(Files.exists(tempDir.resolve(STORAGE_FILE_NAME + ".thumbnail.jpg")));

    assertFalse(Files.exists(tempDir.resolve(STORAGE_FILE_NAME + ".thumbnail.png")));

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldNotThrowExceptionWhenDeletingNonExistingFile() {
    assertDoesNotThrow(() -> adapter.delete(STORAGE_FILE_NAME));

    verifyNoInteractions(fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // DETECT CONTENT TYPE
  // ---------------------------------------------------------------------------

  @Test
  void shouldDetectContentType() throws Exception {
    Path file = tempDir.resolve("document.txt");

    Files.writeString(file, "Hello, World!");

    String contentType = adapter.detectContentType("document.txt");

    assertNotNull(contentType);
    assertFalse(contentType.isBlank());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenDetectingContentTypeOfNonExistingFile() {
    FileStorageException exception =
        assertThrows(FileStorageException.class, () -> adapter.detectContentType("missing.txt"));

    assertEquals("Failed to detect content type: missing.txt", exception.getMessage());

    verifyNoInteractions(fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // LIST FILES
  // ---------------------------------------------------------------------------

  @Test
  void shouldListStoredFiles() throws Exception {
    Files.write(tempDir.resolve("first.txt"), CONTENT);
    Files.write(tempDir.resolve("second.png"), CONTENT);

    Files.createDirectory(tempDir.resolve("directory"));

    List<StoredFileInfo> result = adapter.listFiles();

    assertEquals(2, result.size());

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldReturnEmptyListWhenStorageIsEmpty() throws Exception {
    Files.createDirectories(tempDir);

    List<StoredFileInfo> result = adapter.listFiles();

    assertNotNull(result);
    assertTrue(result.isEmpty());

    verifyNoInteractions(fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // PATH SECURITY
  // ---------------------------------------------------------------------------

  @Test
  void shouldRejectPathTraversalWhenLoadingFile() {
    assertThrows(FileStorageException.class, () -> adapter.load("../outside.txt"));

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldRejectPathTraversalWhenDeletingFile() {
    assertThrows(FileStorageException.class, () -> adapter.delete("../outside.txt"));

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldRejectPathTraversalWhenDetectingContentType() {
    assertThrows(FileStorageException.class, () -> adapter.detectContentType("../outside.txt"));

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenCreatingThumbnailLinkFailsWithIOException() throws IOException {

    byte[] content = {1, 2, 3};

    when(fileEncryptionPort.encrypt(content)).thenReturn(new byte[] {4, 5, 6});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.createLink(any(Path.class), any(Path.class)))
          .thenThrow(new IOException("Link creation failed"));

      assertThatThrownBy(() -> adapter.storeThumbnail("file.jpg", content, ".jpg"))
          .isInstanceOf(FileStorageException.class)
          .hasMessage("Failed to store thumbnail")
          .hasCauseInstanceOf(IOException.class);
    }

    // Временный файл должен быть удалён в finally.
    assertThat(countFiles()).isZero();

    verify(fileEncryptionPort).encrypt(content);
  }

  @Test
  void shouldThrowExceptionWhenCreatingThumbnailLinkIsUnsupported() throws IOException {
    byte[] content = {1, 2, 3};

    when(fileEncryptionPort.encrypt(content)).thenReturn(new byte[] {4, 5, 6});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.createLink(any(Path.class), any(Path.class)))
          .thenThrow(new UnsupportedOperationException("Hard links are unsupported"));

      assertThatThrownBy(() -> adapter.storeThumbnail("file.jpg", content, ".jpg"))
          .isInstanceOf(FileStorageException.class)
          .hasMessage("Failed to store thumbnail")
          .hasCauseInstanceOf(UnsupportedOperationException.class);
    }

    assertThat(countFiles()).isZero();

    verify(fileEncryptionPort).encrypt(content);
  }

  @Test
  void shouldLogWarningWhenTemporaryThumbnailFileDeletionFails() throws IOException {
    byte[] content = {1, 2, 3};
    byte[] encrypted = {4, 5, 6};

    when(fileEncryptionPort.encrypt(content)).thenReturn(encrypted);

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.deleteIfExists(any(Path.class)))
          .thenThrow(new IOException("Deletion failed"));

      assertThatCode(() -> adapter.storeThumbnail("file.jpg", content, ".jpg"))
          .doesNotThrowAnyException();

      filesMock.verify(() -> Files.deleteIfExists(any(Path.class)));
    }

    // Основной файл сохранён, несмотря на ошибку удаления временного файла.
    Path thumbnailPath = tempDir.resolve("file.jpg.thumbnail.jpg");

    assertThat(Files.exists(thumbnailPath)).isTrue();
    assertThat(Files.readAllBytes(thumbnailPath)).isEqualTo(encrypted);

    // Временный файл остался, поскольку удаление было замокировано с ошибкой.
    assertThat(countFiles()).isEqualTo(2);

    verify(fileEncryptionPort).encrypt(content);
  }

  @Test
  void shouldDeleteCreatedFileWhenWritingFails() throws IOException {
    byte[] content = "test content".getBytes(StandardCharsets.UTF_8);

    OutputStream failingOutputStream =
        new OutputStream() {
          @Override
          public void write(int b) throws IOException {
            throw new IOException("Write failed");
          }

          @Override
          public void write(byte[] b) throws IOException {
            throw new IOException("Write failed");
          }

          @Override
          public void write(byte[] b, int off, int len) throws IOException {
            throw new IOException("Write failed");
          }
        };

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.newOutputStream(any(Path.class), any(OpenOption[].class)))
          .thenReturn(failingOutputStream);

      assertThatThrownBy(() -> adapter.store(new ByteArrayInputStream(content), "test.txt"))
          .isInstanceOf(FileStorageException.class)
          .hasMessage("Failed to store file")
          .hasCauseInstanceOf(IOException.class);

      filesMock.verify(() -> Files.deleteIfExists(any(Path.class)));
    }

    verify(fileEncryptionPort).encrypt(content);
  }

  @Test
  void shouldAddSuppressedExceptionWhenFileCleanupFails() throws IOException {
    byte[] content = "test content".getBytes(StandardCharsets.UTF_8);

    OutputStream failingOutputStream =
        new OutputStream() {
          @Override
          public void write(int b) throws IOException {
            throw new IOException("Write failed");
          }

          @Override
          public void write(byte[] b) throws IOException {
            throw new IOException("Write failed");
          }

          @Override
          public void write(byte[] b, int off, int len) throws IOException {
            throw new IOException("Write failed");
          }
        };

    IOException cleanupException = new IOException("Cleanup failed");

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.newOutputStream(any(Path.class), any(OpenOption[].class)))
          .thenReturn(failingOutputStream);

      filesMock.when(() -> Files.deleteIfExists(any(Path.class))).thenThrow(cleanupException);

      FileStorageException exception =
          assertThrows(
              FileStorageException.class,
              () -> adapter.store(new ByteArrayInputStream(content), "test.txt"));

      assertEquals("Failed to store file", exception.getMessage());

      Throwable originalException = exception.getCause();

      assertThat(originalException).isInstanceOf(IOException.class).hasMessage("Write failed");

      assertThat(originalException.getSuppressed()).containsExactly(cleanupException);

      filesMock.verify(() -> Files.deleteIfExists(any(Path.class)));
    }

    verify(fileEncryptionPort).encrypt(content);
  }

  @Test
  void shouldThrowExceptionWhenDeletingFileFails() throws IOException {
    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.deleteIfExists(any(Path.class)))
          .thenThrow(new IOException("Deletion failed"));

      FileStorageException exception =
          assertThrows(FileStorageException.class, () -> adapter.delete("file.txt"));

      assertEquals("Failed to delete file: file.txt.thumbnail.jpg", exception.getMessage());

      assertInstanceOf(IOException.class, exception.getCause());
      assertEquals("Deletion failed", exception.getCause().getMessage());
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldReturnDefaultContentTypeWhenProbeReturnsNull() throws IOException {
    Path file = tempDir.resolve("unknown-file");

    Files.write(file, new byte[] {1, 2, 3});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock.when(() -> Files.probeContentType(file)).thenReturn(null);

      assertEquals("application/octet-stream", adapter.detectContentType("unknown-file"));
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldReturnDefaultContentTypeWhenProbeReturnsBlank() throws IOException {
    Path file = tempDir.resolve("unknown-file");

    Files.write(file, new byte[] {1, 2, 3});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock.when(() -> Files.probeContentType(file)).thenReturn(" ");

      assertEquals("application/octet-stream", adapter.detectContentType("unknown-file"));
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenProbingContentTypeFails() throws IOException {
    Path file = tempDir.resolve("file.txt");

    Files.write(file, new byte[] {1, 2, 3});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.probeContentType(file))
          .thenThrow(new IOException("Content type detection failed"));

      FileStorageException exception =
          assertThrows(FileStorageException.class, () -> adapter.detectContentType("file.txt"));

      assertEquals("Failed to detect content type: file.txt", exception.getMessage());

      assertInstanceOf(IOException.class, exception.getCause());
      assertEquals("Content type detection failed", exception.getCause().getMessage());
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenListingFilesFails() throws IOException {
    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.list(tempDir))
          .thenThrow(new IOException("Directory listing failed"));

      FileStorageException exception =
          assertThrows(FileStorageException.class, () -> adapter.listFiles());

      assertEquals("Failed to list stored files", exception.getMessage());

      assertInstanceOf(IOException.class, exception.getCause());
      assertEquals("Directory listing failed", exception.getCause().getMessage());
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  @Test
  void shouldThrowExceptionWhenReadingFileMetadataFails() throws IOException {
    Path file = tempDir.resolve("file.txt");

    Files.write(file, new byte[] {1, 2, 3});

    try (MockedStatic<Files> filesMock = mockStatic(Files.class, CALLS_REAL_METHODS)) {

      filesMock
          .when(() -> Files.getLastModifiedTime(file))
          .thenThrow(new IOException("Metadata reading failed"));

      FileStorageException exception =
          assertThrows(FileStorageException.class, () -> adapter.listFiles());

      assertEquals("Failed to read file metadata: " + file, exception.getMessage());

      assertInstanceOf(IOException.class, exception.getCause());
      assertEquals("Metadata reading failed", exception.getCause().getMessage());
    }

    verifyNoInteractions(fileEncryptionPort);
  }

  // ---------------------------------------------------------------------------
  // HELPERS
  // ---------------------------------------------------------------------------

  private long countFiles() {
    try (var stream = Files.list(tempDir)) {
      return stream.count();
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}
