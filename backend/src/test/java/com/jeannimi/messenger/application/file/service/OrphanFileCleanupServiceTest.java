package com.jeannimi.messenger.application.file.service;

import static org.mockito.Mockito.*;

import com.jeannimi.messenger.application.port.out.file.FileStorageMaintenancePort;
import com.jeannimi.messenger.application.port.out.file.FileStoragePort;
import com.jeannimi.messenger.application.port.out.file.StoredFileInfo;
import com.jeannimi.messenger.application.port.out.repository.FileAttachmentRepositoryPort;
import com.jeannimi.messenger.domain.message.FileAttachment;
import com.jeannimi.messenger.domain.message.FileAttachmentId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrphanFileCleanupServiceTest {

  private static final Duration ORPHAN_AGE = Duration.ofDays(1);

  private static final Instant OLD_DATE = Instant.parse("2025-01-01T10:00:00Z");

  private static final Instant RECENT_DATE = Instant.now();

  private static final String THUMBNAIL_CONTENT_TYPE = "image/png";

  @Mock private FileStoragePort fileStoragePort;

  @Mock private FileStorageMaintenancePort fileStorageMaintenancePort;

  @Mock private FileAttachmentRepositoryPort fileAttachmentRepositoryPort;

  @InjectMocks private OrphanFileCleanupService service;

  @BeforeEach
  void setUp() {
    lenient().when(fileAttachmentRepositoryPort.findAllStorageFileNames()).thenReturn(List.of());

    lenient().when(fileAttachmentRepositoryPort.findOrphanAttachments()).thenReturn(List.of());
  }

  // ---------------------------------------------------------
  // Orphan physical files
  // ---------------------------------------------------------

  @Test
  void shouldDeleteOldOrphanFile() {

    StoredFileInfo file = fileInfo("orphan.png", OLD_DATE);

    mockStorage(file);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort).delete("orphan.png");
  }

  @Test
  void shouldDeleteOrphanFileTogetherWithThumbnail() {

    StoredFileInfo original = fileInfo("orphan.png", OLD_DATE);
    StoredFileInfo thumbnail = fileInfo("orphan.png.thumbnail.jpg", OLD_DATE);

    mockStorage(original, thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort, times(1)).delete("orphan.png");
    verifyNoMoreInteractions(fileStoragePort);
  }

  @Test
  void shouldNotDeleteFileRegisteredInDatabase() {

    StoredFileInfo original = fileInfo("registered.png", OLD_DATE);
    StoredFileInfo thumbnail = fileInfo("registered.png.thumbnail.jpg", OLD_DATE);

    when(fileAttachmentRepositoryPort.findAllStorageFileNames())
        .thenReturn(List.of("registered.png"));

    mockStorage(original, thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  @Test
  void shouldNotDeleteRecentlyCreatedOrphanFile() {

    StoredFileInfo file = fileInfo("recent.png", RECENT_DATE);

    mockStorage(file);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  @Test
  void shouldNotDeleteOrphanFileWhenModificationDateEqualsThreshold() {

    Instant threshold = Instant.now().minus(ORPHAN_AGE).plusSeconds(1);

    StoredFileInfo file = fileInfo("recent.png", threshold);

    mockStorage(file);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  // ---------------------------------------------------------
  // Thumbnail without original file
  // ---------------------------------------------------------

  @Test
  void shouldDeleteOldThumbnailWhenOriginalFileIsMissing() {

    StoredFileInfo thumbnail = fileInfo("image.png.thumbnail.jpg", OLD_DATE);

    when(fileAttachmentRepositoryPort.findAllStorageFileNames()).thenReturn(List.of("image.png"));

    mockStorage(thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort).delete("image.png");
  }

  @Test
  void shouldNotDeleteRecentThumbnailWhenOriginalFileIsMissing() {

    StoredFileInfo thumbnail = fileInfo("image.png.thumbnail.jpg", RECENT_DATE);

    when(fileAttachmentRepositoryPort.findAllStorageFileNames()).thenReturn(List.of("image.png"));

    mockStorage(thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  @Test
  void shouldUseLatestModificationDateOfRelatedFiles() {

    StoredFileInfo original = fileInfo("image.png", OLD_DATE);

    StoredFileInfo thumbnail = fileInfo("image.png.thumbnail.jpg", RECENT_DATE);

    mockStorage(original, thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  @Test
  void shouldDeleteOldThumbnailWhenOriginalIsMissingAndDatabaseContainsIt() {

    StoredFileInfo thumbnail = fileInfo("image.jpg.thumbnail.jpg", OLD_DATE);

    when(fileAttachmentRepositoryPort.findAllStorageFileNames()).thenReturn(List.of("image.jpg"));

    mockStorage(thumbnail);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort).delete("image.jpg");
  }

  // ---------------------------------------------------------
  // Physical file deletion failures
  // ---------------------------------------------------------

  @Test
  void shouldContinueCleanupWhenPhysicalFileDeletionFails() {

    StoredFileInfo first = fileInfo("first.png", OLD_DATE);
    StoredFileInfo second = fileInfo("second.png", OLD_DATE);

    mockStorage(first, second);

    doThrow(new RuntimeException("Disk error")).when(fileStoragePort).delete(anyString());

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort).delete("first.png");
    verify(fileStoragePort).delete("second.png");
  }

  // ---------------------------------------------------------
  // Orphan database attachments
  // ---------------------------------------------------------

  @Test
  void shouldDeleteDatabaseAttachmentWhenPhysicalFileIsMissing() {

    FileAttachment attachment = createAttachment("missing.png");

    when(fileAttachmentRepositoryPort.findOrphanAttachments()).thenReturn(List.of(attachment));

    mockStorage();

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileAttachmentRepositoryPort).delete(attachment);
  }

  @Test
  void shouldNotDeleteDatabaseAttachmentWhenPhysicalFileExists() {

    FileAttachment attachment = createAttachment("existing.png");

    when(fileAttachmentRepositoryPort.findOrphanAttachments()).thenReturn(List.of(attachment));

    mockStorage(fileInfo("existing.png", OLD_DATE));

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileAttachmentRepositoryPort, never()).delete(any());
  }

  @Test
  void shouldDeleteOnlyDatabaseAttachmentsWithoutPhysicalFiles() {

    FileAttachment missing = createAttachment("missing.png");
    FileAttachment existing = createAttachment("existing.png");

    when(fileAttachmentRepositoryPort.findOrphanAttachments())
        .thenReturn(List.of(missing, existing));

    mockStorage(fileInfo("existing.png", OLD_DATE));

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileAttachmentRepositoryPort).delete(missing);
    verify(fileAttachmentRepositoryPort, never()).delete(existing);
  }

  @Test
  void shouldContinueDeletingDatabaseAttachmentsWhenDeletionFails() {

    FileAttachment first = createAttachment("first.png");
    FileAttachment second = createAttachment("second.png");

    when(fileAttachmentRepositoryPort.findOrphanAttachments()).thenReturn(List.of(first, second));

    mockStorage();

    doThrow(new RuntimeException("Database error"))
        .when(fileAttachmentRepositoryPort)
        .delete(first);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileAttachmentRepositoryPort).delete(first);
    verify(fileAttachmentRepositoryPort).delete(second);
  }

  // ---------------------------------------------------------
  // Empty storage
  // ---------------------------------------------------------

  @Test
  void shouldHandleEmptyStorage() {

    mockStorage();

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort, never()).delete(anyString());
    verify(fileAttachmentRepositoryPort).findAllStorageFileNames();
    verify(fileAttachmentRepositoryPort).findOrphanAttachments();
  }

  @Test
  void shouldListStorageTwiceDuringCleanup() {

    mockStorage();

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStorageMaintenancePort, times(2)).listFiles();
  }

  // ---------------------------------------------------------
  // Multiple orphan files
  // ---------------------------------------------------------

  @Test
  void shouldDeleteMultipleOldOrphanFiles() {

    StoredFileInfo first = fileInfo("first.png", OLD_DATE);
    StoredFileInfo second = fileInfo("second.jpg", OLD_DATE);
    StoredFileInfo third = fileInfo("third.pdf", OLD_DATE);

    mockStorage(first, second, third);

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verify(fileStoragePort).delete("first.png");
    verify(fileStoragePort).delete("second.jpg");
    verify(fileStoragePort).delete("third.pdf");
  }

  @Test
  void shouldKeepAllFilesWhenTheyAreRegisteredInDatabase() {

    List<StoredFileInfo> files =
        List.of(
            fileInfo("first.png", OLD_DATE),
            fileInfo("second.jpg", OLD_DATE),
            fileInfo("third.pdf", OLD_DATE));

    when(fileAttachmentRepositoryPort.findAllStorageFileNames())
        .thenReturn(List.of("first.png", "second.jpg", "third.pdf"));

    mockStorage(files.toArray(StoredFileInfo[]::new));

    service.cleanupOrphanFiles(ORPHAN_AGE);

    verifyNoInteractions(fileStoragePort);
  }

  // ---------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------

  private StoredFileInfo fileInfo(String fileName, Instant lastModified) {
    return new StoredFileInfo(fileName, lastModified);
  }

  private FileAttachment createAttachment(String storageFileName) {

    return FileAttachment.reconstitute(
        new FileAttachmentId(UUID.randomUUID()),
        "original-file.png",
        storageFileName,
        "image/png",
        1024L,
        THUMBNAIL_CONTENT_TYPE,
        OLD_DATE);
  }

  private void mockStorage(StoredFileInfo... files) {

    List<StoredFileInfo> storageFiles = List.of(files);

    when(fileStorageMaintenancePort.listFiles()).thenReturn(storageFiles);
  }
}
