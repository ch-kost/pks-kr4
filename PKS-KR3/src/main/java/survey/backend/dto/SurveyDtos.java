package survey.backend.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import survey.backend.domain.ReadinessLevel;
import survey.backend.domain.SurveyStatus;

/** DTO-контракты опросов и массовых операций. */
public final class SurveyDtos {
  private SurveyDtos() {}

  /** Входная модель создания и изменения карточки. */
  public record SurveyRequest(
      @NotBlank @Size(max = 100) String externalId,
      @NotBlank @Size(max = 200) String title,
      @Size(max = 2000) String description,
      UUID categoryId,
      @NotNull SurveyStatus status,
      @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal responseTarget,
      boolean anonymous,
      @Size(max = 20) Set<@NotBlank @Size(max = 50) String> tags,
      Long version,
      java.util.List<@jakarta.validation.Valid QuestionDraft> questions) {}

  public record QuestionDraft(
      @NotBlank @Size(max = 2000) String text,
      @NotNull @Size(min = 2, max = 10)
          java.util.List<@NotBlank @Size(max = 300) String> options) {}

  /** Выходная карточка опроса. */
  public record SurveyResponse(
      UUID id,
      String externalId,
      String title,
      String description,
      UUID categoryId,
      String categoryCode,
      SurveyStatus status,
      BigDecimal responseTarget,
      boolean anonymous,
      ReadinessLevel readinessLevel,
      boolean archived,
      Instant archivedAt,
      Set<String> tags,
      Instant createdAt,
      Instant updatedAt,
      long version) {}

  /** Поддерживаемые массовые действия. */
  public enum BulkAction {
    ARCHIVE,
    RESTORE,
    SET_STATUS,
    ADD_TAG,
    REMOVE_TAG
  }

  /** Запрос массового изменения. */
  public record BulkRequest(
      @NotNull @Size(min = 1, max = 500) Set<@NotNull UUID> ids,
      @NotNull BulkAction action,
      SurveyStatus status,
      @Size(max = 50) String tag) {}

  /** Результат массовой операции с явным списком ошибок. */
  public record BulkResult(int requested, int succeeded, List<BulkFailure> failures) {}

  /** Ошибка отдельной записи в массовой операции. */
  public record BulkFailure(UUID id, String message) {}
}
