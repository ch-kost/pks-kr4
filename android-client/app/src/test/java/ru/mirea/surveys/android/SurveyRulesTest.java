package ru.mirea.surveys.android;

import java.math.BigDecimal;
import org.junit.Test;
import ru.mirea.surveys.android.util.SurveyRules;

import static org.junit.Assert.*;

public class SurveyRulesTest {
    @Test public void passwordMustMatchServerPolicy() {
        assertNull(SurveyRules.passwordError("Sample#Text42", "tester@example.test"));
        assertNotNull(SurveyRules.passwordError("alllowercase42", "tester@example.test"));
        assertNotNull(SurveyRules.passwordError("Tester#Text42", "tester@example.test"));
        assertNotNull(SurveyRules.passwordError("Sample#Text42" + "я".repeat(32), "a@example.test"));
    }

    @Test public void targetAcceptsDecimalCommaAndUpperBoundary() {
        assertEquals(new BigDecimal("25.50"), SurveyRules.target("25,50"));
        assertEquals(new BigDecimal("100"), SurveyRules.target("100"));
        assertNull(SurveyRules.target(""));
    }

    @Test public void targetRejectsOutOfRangeValues() {
        assertThrows(IllegalArgumentException.class, () -> SurveyRules.target("100.01"));
        assertThrows(IllegalArgumentException.class, () -> SurveyRules.target("-0.01"));
    }
}
