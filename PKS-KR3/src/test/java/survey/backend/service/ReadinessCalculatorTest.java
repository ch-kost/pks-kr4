package survey.backend.service;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import survey.backend.domain.*;

class ReadinessCalculatorTest {
  @Test
  void lifecycle() {
    var c = new ReadinessCalculator();
    assertEquals(ReadinessLevel.LOW, c.calculate(SurveyStatus.DRAFT, null, false));
    assertEquals(ReadinessLevel.HIGH, c.calculate(SurveyStatus.ACTIVE, BigDecimal.TEN, true));
    assertEquals(ReadinessLevel.NOT_APPLICABLE, c.calculate(SurveyStatus.CLOSED, null, true));
  }
}
