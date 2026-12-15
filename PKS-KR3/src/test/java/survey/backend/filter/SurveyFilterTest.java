package survey.backend.filter;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import survey.backend.domain.*;

class SurveyFilterTest {
  @Test
  void search() {
    var f =
        new SmartFilterParser()
            .parse("Опрос status:ACTIVE category:GENERAL anonymous:true target>=10");
    assertEquals(SurveyStatus.ACTIVE, f.status());
    assertTrue(f.anonymous());
    assertEquals(1, f.targets().size());
  }
}
