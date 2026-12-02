package com.jeannimi.messenger.adapter.out.imagethumbnail;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

import com.jeannimi.messenger.application.port.out.file.GeneratedThumbnail;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class ThumbnailatorAdapterTest {

  private final ThumbnailatorAdapter adapter = new ThumbnailatorAdapter();

  @Test
  void shouldReturnOriginalSmallPngWithoutResizing() throws IOException {
    byte[] original = createImage(200, 150, "png");

    GeneratedThumbnail result = adapter.generate(new ByteArrayInputStream(original));

    assertArrayEquals(original, result.content());
    assertEquals(".png", result.extension());
  }

  @Test
  void shouldReturnOriginalSmallJpegWithoutResizing() throws IOException {
    byte[] original = createImage(200, 150, "jpg");

    GeneratedThumbnail result = adapter.generate(new ByteArrayInputStream(original));

    assertArrayEquals(original, result.content());
    assertEquals(".jpg", result.extension());
  }

  @Test
  void shouldResizeLargePngAndConvertItToJpeg() throws IOException {
    byte[] original = createImage(800, 600, "png");

    GeneratedThumbnail result = adapter.generate(new ByteArrayInputStream(original));

    assertNotNull(result.content());
    assertEquals(".jpg", result.extension());

    BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(result.content()));

    assertNotNull(thumbnail);
    assertEquals(320, thumbnail.getWidth());
    assertEquals(240, thumbnail.getHeight());
  }

  @Test
  void shouldResizeLargeJpeg() throws IOException {
    byte[] original = createImage(640, 480, "jpg");

    GeneratedThumbnail result = adapter.generate(new ByteArrayInputStream(original));

    assertEquals(".jpg", result.extension());

    BufferedImage thumbnail = ImageIO.read(new ByteArrayInputStream(result.content()));

    assertNotNull(thumbnail);
    assertEquals(320, thumbnail.getWidth());
    assertEquals(240, thumbnail.getHeight());
  }

  @Test
  void shouldThrowExceptionWhenUploadedFileIsNotAnImage() {
    byte[] invalidContent = "not an image".getBytes();

    ThumbnailGenerationException exception =
        assertThrows(
            ThumbnailGenerationException.class,
            () -> adapter.generate(new ByteArrayInputStream(invalidContent)));

    assertEquals("Uploaded file is not a valid image", exception.getMessage());
  }

  @Test
  void shouldThrowExceptionWhenImageFormatIsUnsupported() throws IOException {
    byte[] original = createImage(100, 100, "gif");

    ThumbnailGenerationException exception =
        assertThrows(
            ThumbnailGenerationException.class,
            () -> adapter.generate(new ByteArrayInputStream(original)));

    assertEquals("Only JPEG and PNG images are supported", exception.getMessage());
  }

  @Test
  void shouldThrowExceptionWhenImageInputStreamCannotBeCreated() throws IOException {
    byte[] original = createImage(100, 100, "png");

    try (MockedStatic<ImageIO> imageIOMock = mockStatic(ImageIO.class, CALLS_REAL_METHODS)) {

      imageIOMock.when(() -> ImageIO.createImageInputStream(any())).thenReturn(null);

      ThumbnailGenerationException exception =
          assertThrows(
              ThumbnailGenerationException.class,
              () -> adapter.generate(new ByteArrayInputStream(original)));

      assertEquals("Unable to read uploaded image", exception.getMessage());
    }
  }

  @Test
  void shouldThrowExceptionWhenReadingOriginalStreamFails() {
    InputStream failingInputStream =
        new InputStream() {
          @Override
          public int read() throws IOException {
            throw new IOException("Read failed");
          }
        };

    ThumbnailGenerationException exception =
        assertThrows(
            ThumbnailGenerationException.class, () -> adapter.generate(failingInputStream));

    assertEquals("Failed to generate image thumbnail", exception.getMessage());

    assertEquals("Read failed", exception.getCause().getMessage());
  }

  @Test
  void shouldThrowExceptionWhenImageDimensionsAreInvalid() throws IOException {
    ImageReader reader = mock(ImageReader.class);

    org.mockito.Mockito.when(reader.getFormatName()).thenReturn("png");
    org.mockito.Mockito.when(reader.getWidth(0)).thenReturn(0);
    org.mockito.Mockito.when(reader.getHeight(0)).thenReturn(100);

    assertReaderException(reader, "Invalid image dimensions");
  }

  @Test
  void shouldThrowExceptionWhenImageExceedsPixelLimit() throws IOException {
    ImageReader reader = mock(ImageReader.class);

    org.mockito.Mockito.when(reader.getFormatName()).thenReturn("png");
    org.mockito.Mockito.when(reader.getWidth(0)).thenReturn(5001);
    org.mockito.Mockito.when(reader.getHeight(0)).thenReturn(5000);

    assertReaderException(reader, "Image dimensions exceed the allowed limit");
  }

  @Test
  void shouldThrowExceptionWhenImageDecodingReturnsNull() throws IOException {
    ImageReader reader = mock(ImageReader.class);

    org.mockito.Mockito.when(reader.getFormatName()).thenReturn("png");
    org.mockito.Mockito.when(reader.getWidth(0)).thenReturn(640);
    org.mockito.Mockito.when(reader.getHeight(0)).thenReturn(480);
    org.mockito.Mockito.when(reader.read(0)).thenReturn(null);

    assertReaderException(reader, "Failed to decode uploaded image");
  }

  private void assertReaderException(ImageReader reader, String expectedMessage)
      throws IOException {

    byte[] original = createImage(100, 100, "png");

    try (ImageInputStream imageInput =
            ImageIO.createImageInputStream(new ByteArrayInputStream(original));
        MockedStatic<ImageIO> imageIOMock = mockStatic(ImageIO.class, CALLS_REAL_METHODS)) {

      imageIOMock
          .when(() -> ImageIO.getImageReaders(any(ImageInputStream.class)))
          .thenReturn(List.of(reader).iterator());

      ThumbnailGenerationException exception =
          assertThrows(
              ThumbnailGenerationException.class,
              () -> adapter.generate(new ByteArrayInputStream(original)));

      assertEquals(expectedMessage, exception.getMessage());

      verify(reader).dispose();
    }
  }

  private byte[] createImage(int width, int height, String format) throws IOException {

    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);

    ByteArrayOutputStream output = new ByteArrayOutputStream();

    boolean written = ImageIO.write(image, format, output);

    if (!written) {
      throw new IllegalStateException("No ImageIO writer for format: " + format);
    }

    return output.toByteArray();
  }
}
