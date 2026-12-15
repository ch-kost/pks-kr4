package ru.mirea.surveys.android.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public final class SurveyRules {
    private SurveyRules() {}

    public static String passwordError(String password, String email) {
        if (password.length() < 12 || password.length() > 128) {
            return "Пароль должен содержать от 12 до 128 символов.";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "Пароль должен занимать не более 72 байт UTF-8.";
        }
        if (password.chars().noneMatch(Character::isUpperCase)
                || password.chars().noneMatch(Character::isLowerCase)
                || password.chars().noneMatch(Character::isDigit)
                || password.chars().allMatch(Character::isLetterOrDigit)) {
            return "Нужны прописная и строчная буквы, цифра и специальный символ.";
        }
        String username = email.toLowerCase(Locale.ROOT).split("@", 2)[0];
        if (username.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(username)) {
            return "Пароль не должен содержать имя учётной записи.";
        }
        return null;
    }

    public static BigDecimal target(String value) {
        if (value.trim().isEmpty()) return null;
        BigDecimal number = new BigDecimal(value.trim().replace(',', '.'));
        if (number.signum() < 0 || number.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Целевая доля должна быть от 0 до 100.");
        }
        return number;
    }

    public static Set<String> tags(String value) {
        Set<String> tags = new LinkedHashSet<>();
        for (String part : value.split(",")) {
            String tag = part.trim();
            if (tag.isEmpty()) continue;
            if (tag.length() > 50) throw new IllegalArgumentException("Тег длиннее 50 символов.");
            tags.add(tag);
        }
        if (tags.size() > 20) throw new IllegalArgumentException("Допустимо не более 20 тегов.");
        return tags;
    }
}
