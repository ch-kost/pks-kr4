package ru.mirea.surveys.android.util;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;

import ru.mirea.surveys.android.model.SurveyModels.Role;
import ru.mirea.surveys.android.model.SurveyModels.Status;

public final class UiText {
    private UiText() {}

    public static String status(Status status) {
        return switch (status) {
            case DRAFT -> "Черновик";
            case ACTIVE -> "Активный";
            case CLOSED -> "Завершён";
        };
    }

    public static String status(String value) {
        try {
            return status(Status.valueOf(value));
        } catch (IllegalArgumentException error) {
            return value;
        }
    }

    public static String readiness(String value) {
        return switch (value) {
            case "NOT_APPLICABLE" -> "Не оценивается";
            case "LOW" -> "Низкая";
            case "MEDIUM" -> "Средняя";
            case "HIGH" -> "Высокая";
            case "CRITICAL" -> "Критическая";
            default -> value;
        };
    }

    public static String roles(Set<Role> roles) {
        return String.join(", ", roles.stream().sorted().map(role -> switch (role) {
            case ADMIN -> "Администратор";
            case EDITOR -> "Редактор";
            case VIEWER -> "Наблюдатель";
        }).toArray(String[]::new));
    }

    public static String date(String value) {
        if (value == null) return "—";
        return DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.getDefault())
                .withZone(ZoneId.systemDefault()).format(Instant.parse(value));
    }

    public static String percent(BigDecimal value) {
        return value == null ? "—" : value.stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }
}
