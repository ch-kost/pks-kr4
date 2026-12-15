package ru.mirea.surveys.android;

import org.junit.Test;
import ru.mirea.surveys.android.model.SurveyModels.Status;
import ru.mirea.surveys.android.util.UiText;

import static org.junit.Assert.assertEquals;

public class UiTextTest {
    @Test public void displaysSurveyStatusInRussian() {
        assertEquals("Черновик", UiText.status(Status.DRAFT));
        assertEquals("Активный", UiText.status("ACTIVE"));
        assertEquals("Завершён", UiText.status(Status.CLOSED));
    }

    @Test public void displaysComputedReadinessInRussian() {
        assertEquals("Не оценивается", UiText.readiness("NOT_APPLICABLE"));
        assertEquals("Высокая", UiText.readiness("HIGH"));
    }
}
