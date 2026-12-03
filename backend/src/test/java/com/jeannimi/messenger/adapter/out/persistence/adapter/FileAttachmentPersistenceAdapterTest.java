package com.jeannimi.messenger.adapter.out.persistence.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.out.persistence.entity.FileAttachmentJpaEntity;
import com.jeannimi.messenger.adapter.out.persistence.mapper.FileAttachmentPersistenceMapper;
import com.jeannimi.messenger.adapter.out.persistence.repository.FileAttachmentJpaRepository;
import com.jeannimi.messenger.domain.message.FileAttachment;
import com.jeannimi.messenger.domain.message.FileAttachmentId;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FileAttachmentPersistenceAdapterTest {

  private static final UUID FILE_ATTACHMENT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final UUID SECOND_FILE_ATTACHMENT_UUID =
      UUID.fromString("00000000-0000-0000-0000-000000000002");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final String ORIGINAL_FILE_NAME = "document.pdf";
  private static final String STORAGE_FILE_NAME = "encrypted-file-1";
  private static final String CONTENT_TYPE = "application/pdf";
  private static final long SIZE = 1024L;
  private static final String THUMBNAIL_CONTENT_TYPE = "image/jpeg";

  @Mock private FileAttachmentJpaRepository fileAttachmentJpaRepository;

  private FileAttachmentPersistenceMapper fileAttachmentPersistenceMapper;

  private FileAttachmentPersistenceAdapter adapter;

  @BeforeEach
  void setUp() {
    fileAttachmentPersistenceMapper = new FileAttachmentPersistenceMapper();

    adapter =
        new FileAttachmentPersistenceAdapter(
            fileAttachmentJpaRepository, fileAttachmentPersistenceMapper);
  }

  @Test
  void shouldFindAllStorageFileNames() {
    List<String> expected = List.of("file-1", "file-2");

    when(fileAttachmentJpaRepository.findAllStorageFileNames()).thenReturn(expected);

    List<String> result = adapter.findAllStorageFileNames();

    assertThat(result).isEqualTo(expected);

    verify(fileAttachmentJpaRepository).findAllStorageFileNames();
    verifyNoMoreInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldFindOrphanAttachments() {
    FileAttachmentJpaEntity firstEntity =
        createFileAttachmentEntity(FILE_ATTACHMENT_UUID, "document.pdf", "encrypted-file-1");

    FileAttachmentJpaEntity secondEntity =
        createFileAttachmentEntity(SECOND_FILE_ATTACHMENT_UUID, "image.png", "encrypted-file-2");

    when(fileAttachmentJpaRepository.findOrphanAttachments())
        .thenReturn(List.of(firstEntity, secondEntity));

    List<FileAttachment> result = adapter.findOrphanAttachments();

    assertThat(result).hasSize(2);

    assertThat(result.get(0).getId()).isEqualTo(new FileAttachmentId(FILE_ATTACHMENT_UUID));
    assertThat(result.get(0).getOriginalFileName()).isEqualTo("document.pdf");
    assertThat(result.get(0).getStorageFileName()).isEqualTo("encrypted-file-1");

    assertThat(result.get(1).getId()).isEqualTo(new FileAttachmentId(SECOND_FILE_ATTACHMENT_UUID));
    assertThat(result.get(1).getOriginalFileName()).isEqualTo("image.png");
    assertThat(result.get(1).getStorageFileName()).isEqualTo("encrypted-file-2");

    verify(fileAttachmentJpaRepository).findOrphanAttachments();
    verifyNoMoreInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldReturnEmptyListWhenNoOrphanAttachmentsExist() {
    when(fileAttachmentJpaRepository.findOrphanAttachments()).thenReturn(List.of());

    List<FileAttachment> result = adapter.findOrphanAttachments();

    assertThat(result).isEmpty();

    verify(fileAttachmentJpaRepository).findOrphanAttachments();
    verifyNoMoreInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldDeleteAllByIds() {
    List<FileAttachmentId> ids =
        List.of(
            new FileAttachmentId(FILE_ATTACHMENT_UUID),
            new FileAttachmentId(SECOND_FILE_ATTACHMENT_UUID));

    List<UUID> expectedIds = List.of(FILE_ATTACHMENT_UUID, SECOND_FILE_ATTACHMENT_UUID);

    when(fileAttachmentJpaRepository.deleteAllByIds(expectedIds)).thenReturn(2);

    int result = adapter.deleteAllByIds(ids);

    assertThat(result).isEqualTo(2);

    verify(fileAttachmentJpaRepository).deleteAllByIds(expectedIds);
    verifyNoMoreInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldReturnZeroWhenDeletingNullIds() {
    int result = adapter.deleteAllByIds(null);

    assertThat(result).isZero();

    verifyNoInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldReturnZeroWhenDeletingEmptyIds() {
    int result = adapter.deleteAllByIds(List.of());

    assertThat(result).isZero();

    verifyNoInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldDeleteFileAttachment() {
    FileAttachment attachment = createFileAttachment(FILE_ATTACHMENT_UUID);

    adapter.delete(attachment);

    verify(fileAttachmentJpaRepository).deleteById(FILE_ATTACHMENT_UUID);
    verifyNoMoreInteractions(fileAttachmentJpaRepository);
  }

  @Test
  void shouldDoNothingWhenDeletingNullFileAttachment() {
    adapter.delete(null);

    verifyNoInteractions(fileAttachmentJpaRepository);
  }

  private FileAttachment createFileAttachment(UUID id) {
    return FileAttachment.reconstitute(
        new FileAttachmentId(id),
        ORIGINAL_FILE_NAME,
        STORAGE_FILE_NAME,
        CONTENT_TYPE,
        SIZE,
        THUMBNAIL_CONTENT_TYPE,
        CREATED_AT);
  }

  private FileAttachmentJpaEntity createFileAttachmentEntity(
      UUID id, String originalFileName, String storageFileName) {

    return new FileAttachmentJpaEntity(
        id,
        originalFileName,
        storageFileName,
        CONTENT_TYPE,
        SIZE,
        THUMBNAIL_CONTENT_TYPE,
        CREATED_AT);
  }
}
