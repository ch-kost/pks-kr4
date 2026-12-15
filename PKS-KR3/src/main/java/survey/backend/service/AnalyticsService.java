package survey.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import survey.backend.dto.AnalyticsDtos.AnalyticsResponse;
import survey.backend.dto.AnalyticsDtos.NamedCount;
import survey.backend.repository.SurveyRepository;

/** Формирует компактную аналитическую сводку на стороне базы. */
@Service
public class AnalyticsService {
  private final SurveyRepository surveys;

  public AnalyticsService(SurveyRepository surveys) {
    this.surveys = surveys;
  }

  @Transactional(readOnly = true)
  public AnalyticsResponse summary() {
    long total = surveys.count();
    long active = surveys.countByArchivedFalse();
    long archived = surveys.countByArchivedTrue();
    long anonymousCount = surveys.countByArchivedFalseAndAnonymousTrue();
    BigDecimal average = surveys.responseTargetForActive();
    if (average != null) average = average.setScale(2, RoundingMode.HALF_UP);
    return new AnalyticsResponse(
        total,
        active,
        archived,
        anonymousCount,
        average,
        map(surveys.countActiveByGroup()),
        map(surveys.countActiveByStatus()),
        map(surveys.countActiveByReadiness()));
  }

  private static List<NamedCount> map(List<Object[]> rows) {
    return rows.stream()
        .map(row -> new NamedCount(String.valueOf(row[0]), ((Number) row[1]).longValue()))
        .toList();
  }
}
