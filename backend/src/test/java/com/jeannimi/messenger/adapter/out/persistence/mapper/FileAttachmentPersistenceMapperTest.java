package com.jeannimi.messenger.adapter.out.persistence.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.jeannimi.messenger.adapter.out.persistence.entity.FileAttachmentJpaEntity;
import com.jeannimi.messenger.domain.message.FileAttachment;
import com.jeannimi.messenger.domain.message.FileAttachmentId;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FileAttachmentPersistenceMapperTest {

  private static final UUID ATTACHMENT_UUID =
      UUID.fromString("50000000-0000-0000-0000-000000000001");

  private static final Instant CREATED_AT = Instant.parse("2026-01-01T10:00:00Z");

  private static final String ORIGINAL_FILE_NAME = "photo.png";
  private static final String STORAGE_FILE_NAME = "encrypted-file.bin";
  private static final String CONTENT_TYPE = "image/png";
  private static final String THUMBNAIL_CONTENT_TYPE = "image/jpeg";
  private static final long SIZE = 1024L;

  private final FileAttachmentPersistenceMapper mapper = new FileAttachmentPersistenceMapper();

  @Test
  void toDomainShouldReturnNullWhenEntityIsNull() {
    assertNull(mapper.toDomain(null));
  }

  @Test
  void toDomainShouldMapAllFields() {
    FileAttachmentJpaEntity entity =
        new FileAttachmentJpaEntity(
            ATTACHMENT_UUID,
            ORIGINAL_FILE_NAME,
            STORAGE_FILE_NAME,
            CONTENT_TYPE,
            SIZE,
            THUMBNAIL_CONTENT_TYPE,
            CREATED_AT);

    FileAttachment result = mapper.toDomain(entity);

    assertEquals(new FileAttachmentId(ATTACHMENT_UUID), result.getId());
    assertEquals(ORIGINAL_FILE_NAME, result.getOriginalFileName());
    assertEquals(STORAGE_FILE_NAME, result.getStorageFileName());
    assertEquals(CONTENT_TYPE, result.getContentType());
    assertEquals(SIZE, result.getSize());
    assertEquals(THUMBNAIL_CONTENT_TYPE, result.getThumbnailContentType());
    assertEquals(CREATED_AT, result.getCreatedAt());
  }

  @Test
  void toEntityShouldReturnNullWhenAttachmentIsNull() {
    assertNull(mapper.toEntity(null));
  }

  @Test
  void toEntityShouldMapAllFields() {
    FileAttachment attachment =
        FileAttachment.reconstitute(
            new FileAttachmentId(ATTACHMENT_UUID),
            ORIGINAL_FILE_NAME,
            STORAGE_FILE_NAME,
            CONTENT_TYPE,
            SIZE,
            THUMBNAIL_CONTENT_TYPE,
            CREATED_AT);

    FileAttachmentJpaEntity result = mapper.toEntity(attachment);

    assertEquals(ATTACHMENT_UUID, result.getId());
    assertEquals(ORIGINAL_FILE_NAME, result.getOriginalFileName());
    assertEquals(STORAGE_FILE_NAME, result.getStorageFileName());
    assertEquals(CONTENT_TYPE, result.getContentType());
    assertEquals(SIZE, result.getSize());
    assertEquals(THUMBNAIL_CONTENT_TYPE, result.getThumbnailContentType());
    assertEquals(CREATED_AT, result.getCreatedAt());
  }
}
