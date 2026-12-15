package survey.backend.filter;

import java.math.BigDecimal;
import java.util.List;
import survey.backend.domain.ReadinessLevel;
import survey.backend.domain.SurveyStatus;

/** Результат безопасного разбора строки умного фильтра. */
public record SurveyFilter(
    String freeText,
    String category,
    SurveyStatus status,
    Boolean anonymous,
    ReadinessLevel readiness,
    String tag,
    Boolean archived,
    List<TargetConstraint> targets) {

  public enum Operator {
    LT,
    LTE,
    EQ,
    GTE,
    GT
  }

  public record TargetConstraint(Operator operator, BigDecimal value) {}
}
