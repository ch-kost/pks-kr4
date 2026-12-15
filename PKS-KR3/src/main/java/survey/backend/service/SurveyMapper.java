package survey.backend.service;

import java.util.Set;
import org.springframework.stereotype.Component;
import survey.backend.domain.Survey;
import survey.backend.dto.SurveyDtos.SurveyResponse;

/** Преобразует entity в публичный DTO внутри активной транзакции. */
@Component
public class SurveyMapper {
  public SurveyResponse toResponse(Survey survey) {
    return new SurveyResponse(
        survey.getId(),
        survey.getExternalId(),
        survey.getTitle(),
        survey.getDescription(),
        survey.getCategory() == null ? null : survey.getCategory().getId(),
        survey.getCategory() == null ? null : survey.getCategory().getCode(),
        survey.getStatus(),
        survey.getResponseTarget(),
        survey.isAnonymous(),
        survey.getReadinessLevel(),
        survey.isArchived(),
        survey.getArchivedAt(),
        Set.copyOf(survey.getTags()),
        survey.getCreatedAt(),
        survey.getUpdatedAt(),
        survey.getVersion());
  }
}
