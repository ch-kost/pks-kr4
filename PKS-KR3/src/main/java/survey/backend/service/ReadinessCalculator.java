package survey.backend.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Component;
import survey.backend.domain.*;

@Component
public class ReadinessCalculator {
  public ReadinessLevel calculate(SurveyStatus status, BigDecimal target, boolean anonymous) {
    if (status == SurveyStatus.CLOSED) return ReadinessLevel.NOT_APPLICABLE;
    if (status == SurveyStatus.DRAFT) return ReadinessLevel.LOW;
    return target == null || target.signum() == 0 ? ReadinessLevel.MEDIUM : ReadinessLevel.HIGH;
  }
}
