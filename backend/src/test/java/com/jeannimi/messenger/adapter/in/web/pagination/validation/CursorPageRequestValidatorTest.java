package com.jeannimi.messenger.adapter.in.web.pagination.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.jeannimi.messenger.adapter.in.web.pagination.CursorPageRequest;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CursorPageRequestValidatorTest {

  private CursorPageRequestValidator validator;
  private ConstraintValidatorContext context;

  @BeforeEach
  void setUp() {
    validator = new CursorPageRequestValidator();
    context = mock(ConstraintValidatorContext.class);
  }

  @Test
  void shouldReturnTrueWhenRequestIsNull() {
    assertThat(validator.isValid(null, context)).isTrue();

    verifyNoInteractions(context);
  }

  @Test
  void shouldReturnTrueWhenCursorIsEmpty() {
    CursorPageRequest request = new CursorPageRequest(null, null, null);

    assertThat(validator.isValid(request, context)).isTrue();

    verifyNoInteractions(context);
  }

  @Test
  void shouldReturnTrueWhenBothCursorFieldsAreProvided() {
    CursorPageRequest request =
        new CursorPageRequest(UUID.randomUUID(), Instant.parse("2026-12-11T10:00:00Z"), 20);

    assertThat(validator.isValid(request, context)).isTrue();

    verifyNoInteractions(context);
  }

  @Test
  void shouldReturnFalseWhenCursorIdProvidedWithoutTime() {
    ConstraintValidatorContext.ConstraintViolationBuilder violationBuilder =
        mock(ConstraintValidatorContext.ConstraintViolationBuilder.class);

    ConstraintValidatorContext.ConstraintViolationBuilder.NodeBuilderCustomizableContext
        nodeBuilder =
            mock(
                ConstraintValidatorContext.ConstraintViolationBuilder.NodeBuilderCustomizableContext
                    .class);

    when(context.buildConstraintViolationWithTemplate(
            "cursorTime is required when cursorId is provided"))
        .thenReturn(violationBuilder);
    when(violationBuilder.addPropertyNode("cursorTime")).thenReturn(nodeBuilder);

    CursorPageRequest request = new CursorPageRequest(UUID.randomUUID(), null, 20);

    assertThat(validator.isValid(request, context)).isFalse();

    verify(context).disableDefaultConstraintViolation();
    verify(context)
        .buildConstraintViolationWithTemplate("cursorTime is required when cursorId is provided");
    verify(violationBuilder).addPropertyNode("cursorTime");
    verify(nodeBuilder).addConstraintViolation();
  }

  @Test
  void shouldReturnFalseWhenCursorTimeProvidedWithoutId() {
    ConstraintValidatorContext.ConstraintViolationBuilder violationBuilder =
        mock(ConstraintValidatorContext.ConstraintViolationBuilder.class);

    ConstraintValidatorContext.ConstraintViolationBuilder.NodeBuilderCustomizableContext
        nodeBuilder =
            mock(
                ConstraintValidatorContext.ConstraintViolationBuilder.NodeBuilderCustomizableContext
                    .class);

    when(context.buildConstraintViolationWithTemplate(
            "cursorId is required when cursorTime is provided"))
        .thenReturn(violationBuilder);
    when(violationBuilder.addPropertyNode("cursorId")).thenReturn(nodeBuilder);

    CursorPageRequest request =
        new CursorPageRequest(null, Instant.parse("2026-12-11T10:00:00Z"), 20);

    assertThat(validator.isValid(request, context)).isFalse();

    verify(context).disableDefaultConstraintViolation();
    verify(context)
        .buildConstraintViolationWithTemplate("cursorId is required when cursorTime is provided");
    verify(violationBuilder).addPropertyNode("cursorId");
    verify(nodeBuilder).addConstraintViolation();
  }
}
