package survey.backend.filter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import survey.backend.domain.ReadinessLevel;
import survey.backend.domain.SurveyStatus;
import survey.backend.error.BadRequestException;

/**
 * Разбирает человекочитаемый фильтр в типобезопасную модель.
 *
 * <p>Исходная строка фильтра не объединяется с SQL/JPQL. Парсер принимает только известные команды,
 * а Criteria API передаёт значения через параметры.
 */
@Component
public class SmartFilterParser {
  private static final Pattern TOKEN = Pattern.compile("\\\"([^\\\"]*)\\\"|(\\S+)");
  private static final Pattern GRADE =
      Pattern.compile(
          "^(?:цель|target)(<=|>=|=|<|>)([0-9]+(?:[.,][0-9]{1,2})?)$",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  /** Разбирает строку; по умолчанию исключает архивные записи. */
  public SurveyFilter parse(String source) {
    List<String> free = new ArrayList<>();
    String category = null;
    SurveyStatus status = null;
    Boolean anonymous = null;
    ReadinessLevel readiness = null;
    String tag = null;
    Boolean archived = false;
    List<SurveyFilter.TargetConstraint> targets = new ArrayList<>();

    if (source == null || source.isBlank()) {
      return new SurveyFilter("", null, null, null, null, null, false, List.of());
    }
    if (source.length() > 500) throw new BadRequestException("Строка фильтра слишком длинная");

    Matcher matcher = TOKEN.matcher(source.trim());
    while (matcher.find()) {
      String raw = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
      String token = raw.trim();
      if (token.isEmpty()) continue;
      String lower = token.toLowerCase(Locale.ROOT);

      Matcher gradeMatcher = GRADE.matcher(lower);
      if (gradeMatcher.matches()) {
        BigDecimal value = new BigDecimal(gradeMatcher.group(2).replace(',', '.'));
        if (value.compareTo(new BigDecimal("0.00")) < 0
            || value.compareTo(new BigDecimal("100.00")) > 0) {
          throw new BadRequestException("Значение целевой доли ответов должно быть от 0 до 100");
        }
        targets.add(new SurveyFilter.TargetConstraint(operator(gradeMatcher.group(1)), value));
        continue;
      }

      int colon = token.indexOf(':');
      if (colon > 0) {
        String key = lower.substring(0, colon);
        String value = stripQuotes(token.substring(colon + 1).trim());
        String normalized = value.toLowerCase(Locale.ROOT);
        switch (key) {
          case "категория", "category" -> category = value;
          case "статус", "status" -> status = status(normalized);
          case "анонимный", "anonymous" -> anonymous = booleanValue(normalized, "долг");
          case "готовность", "readiness" -> readiness = readiness(normalized);
          case "тег", "tag" -> tag = value;
          case "архив", "archived" -> archived = archivedValue(normalized);
          default -> free.add(token);
        }
      } else {
        free.add(token);
      }
    }
    return new SurveyFilter(
        String.join(" ", free),
        blankToNull(category),
        status,
        anonymous,
        readiness,
        blankToNull(tag),
        archived,
        List.copyOf(targets));
  }

  private static SurveyFilter.Operator operator(String value) {
    return switch (value) {
      case "<" -> SurveyFilter.Operator.LT;
      case "<=" -> SurveyFilter.Operator.LTE;
      case "=" -> SurveyFilter.Operator.EQ;
      case ">=" -> SurveyFilter.Operator.GTE;
      case ">" -> SurveyFilter.Operator.GT;
      default -> throw new BadRequestException("Неизвестный оператор целевой доли ответов");
    };
  }

  private static SurveyStatus status(String value) {
    try {
      return SurveyStatus.valueOf(value.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Статус: DRAFT, ACTIVE, CLOSED");
    }
  }

  private static ReadinessLevel readiness(String value) {
    return switch (value) {
      case "не_применяется", "неприменимо", "not_applicable", "n/a" ->
          ReadinessLevel.NOT_APPLICABLE;
      case "низкий", "low" -> ReadinessLevel.LOW;
      case "средний", "medium" -> ReadinessLevel.MEDIUM;
      case "высокий", "high" -> ReadinessLevel.HIGH;
      case "критический", "critical" -> ReadinessLevel.CRITICAL;
      default -> throw new BadRequestException("Неизвестный риск: " + value);
    };
  }

  private static Boolean booleanValue(String value, String field) {
    return switch (value) {
      case "да", "yes", "true", "1" -> true;
      case "нет", "no", "false", "0" -> false;
      default -> throw new BadRequestException("Поле «" + field + "» принимает да/нет");
    };
  }

  private static Boolean archivedValue(String value) {
    if (value.equals("все") || value.equals("all")) return null;
    return booleanValue(value, "архив");
  }

  private static String stripQuotes(String value) {
    return value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")
        ? value.substring(1, value.length() - 1)
        : value;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
