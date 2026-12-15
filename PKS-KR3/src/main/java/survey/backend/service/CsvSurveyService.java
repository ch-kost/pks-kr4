package survey.backend.service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import survey.backend.config.AppProperties;
import survey.backend.domain.Survey;
import survey.backend.domain.SurveyCategory;
import survey.backend.domain.SurveyStatus;
import survey.backend.dto.ImportDtos.ImportMode;
import survey.backend.dto.ImportDtos.ImportPreview;
import survey.backend.dto.ImportDtos.ImportResult;
import survey.backend.dto.ImportDtos.RowIssue;
import survey.backend.dto.SurveyDtos.SurveyRequest;
import survey.backend.dto.SurveyDtos.SurveyResponse;
import survey.backend.error.BadRequestException;
import survey.backend.filter.SmartFilterParser;
import survey.backend.filter.SurveySpecifications;
import survey.backend.repository.SurveyCategoryRepository;
import survey.backend.repository.SurveyRepository;

/**
 * Защищённый CSV import/export.
 *
 * <p>Предварительная проверка отделена от импорта: ошибки видны до записи в базу. При экспорте
 * нейтрализуются значения, которые Excel может воспринять как формулы.
 */
@Service
public class CsvSurveyService {
  private static final String[] HEADERS = {
    "externalId",
    "description",
    "title",
    "category",
    "status",
    "responseTarget",
    "anonymous",
    "tags",
    "questions"
  };

  private final com.fasterxml.jackson.databind.ObjectMapper json;
  private final SurveyWorkflowService workflow;
  private final SurveyRepository surveys;
  private final SurveyCategoryRepository categories;
  private final SurveyService surveyService;
  private final SmartFilterParser parser;
  private final SurveyMapper mapper;
  private final Validator validator;
  private final AppProperties properties;
  private final AuditService audit;

  public CsvSurveyService(
      com.fasterxml.jackson.databind.ObjectMapper json,
      SurveyWorkflowService workflow,
      SurveyRepository surveys,
      SurveyCategoryRepository categories,
      SurveyService surveyService,
      SmartFilterParser parser,
      SurveyMapper mapper,
      Validator validator,
      AppProperties properties,
      AuditService audit) {
    this.json = json;
    this.workflow = workflow;
    this.surveys = surveys;
    this.categories = categories;
    this.surveyService = surveyService;
    this.parser = parser;
    this.mapper = mapper;
    this.validator = validator;
    this.properties = properties;
    this.audit = audit;
  }

  /** Проверяет CSV без записи в базу. */
  @Transactional(readOnly = true)
  public ImportPreview preview(MultipartFile file, ImportMode mode) {
    ParsedFile parsed = parse(file, mode == null ? ImportMode.CREATE_ONLY : mode);
    return new ImportPreview(
        parsed.totalRows(),
        parsed.rows().size(),
        (int) parsed.issues().stream().map(RowIssue::row).distinct().count(),
        parsed.issues());
  }

  /** Применяет только валидные строки и возвращает детальный итог. */
  public ImportResult apply(MultipartFile file, ImportMode mode) {
    ImportMode effectiveMode = mode == null ? ImportMode.CREATE_ONLY : mode;
    ParsedFile parsed = parse(file, effectiveMode);
    int created = 0;
    int updated = 0;
    int skipped = (int) parsed.issues().stream().map(RowIssue::row).distinct().count();
    List<RowIssue> runtimeIssues = new ArrayList<>(parsed.issues());

    for (ParsedRow row : parsed.rows()) {
      try {
        if (surveyService.upsertFromImport(row.request(), effectiveMode == ImportMode.CREATE_ONLY)) created++;
        else updated++;
      } catch (RuntimeException ex) {
        runtimeIssues.add(new RowIssue(row.rowNumber(), "row", SurveyService.rowError(ex)));
        skipped++;
      }
    }
    audit.record(
        "SURVEY_CSV_IMPORTED",
        "SURVEY",
        null,
        "Импортирован CSV со опросами",
        Map.of(
            "created",
            created,
            "updated",
            updated,
            "skipped",
            skipped,
            "mode",
            effectiveMode.name()));
    return new ImportResult(
        parsed.totalRows(), created, updated, skipped, List.copyOf(runtimeIssues));
  }

  /** Потоково экспортирует текущую выборку без загрузки всего набора в память. */
  @Transactional
  public void export(String query, OutputStream output) throws IOException {
    var specification = SurveySpecifications.from(parser.parse(query));
    // BOM записывается до создания CSVPrinter, иначе заголовок окажется перед BOM.
    output.write("\ufeff".getBytes(StandardCharsets.UTF_8));
    try (Writer writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
        CSVPrinter printer =
            new CSVPrinter(writer, CSVFormat.DEFAULT.builder().setHeader(HEADERS).get())) {
      int page = 0;
      while (true) {
        var result =
            surveys.findAll(
                specification,
                PageRequest.of(
                    page,
                    500,
                    Sort.by("description").ascending().and(Sort.by("title").ascending())));
        for (Survey survey : result.getContent()) {
          SurveyResponse dto = mapper.toResponse(survey);
          printer.printRecord(
              safeCell(dto.externalId()),
              safeCell(dto.description()),
              safeCell(dto.title()),
              safeCell(dto.categoryCode()),
              dto.status(),
              dto.responseTarget(),
              dto.anonymous(),
              safeCell(String.join("|", dto.tags())),
              json.writeValueAsString(workflow.questionDrafts(dto.id())));
        }
        if (result.isLast()) break;
        page++;
      }
      printer.flush();
    }
    audit.record(
        "SURVEY_CSV_EXPORTED",
        "SURVEY",
        null,
        "Экспортирована выборка опросов",
        Map.of("query", query == null ? "" : query));
  }

  private ParsedFile parse(MultipartFile file, ImportMode mode) {
    if (file == null || file.isEmpty()) throw new BadRequestException("Выберите непустой CSV-файл");
    List<ParsedRow> validRows = new ArrayList<>();
    List<RowIssue> issues = new ArrayList<>();
    Set<String> externalIdsInFile = new LinkedHashSet<>();
    int total = 0;

    CSVFormat format =
        CSVFormat.DEFAULT
            .builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .get();
    try (CSVParser csv =
            CSVParser.parse(
                new String(file.getBytes(), StandardCharsets.UTF_8).replaceFirst("^\uFEFF", ""),
                format)) {
      validateHeaders(csv.getHeaderMap());
      for (CSVRecord record : csv) {
        total++;
        long rowNumber = record.getRecordNumber() + 1;
        if (total > properties.importLimits().maxRows()) {
          throw new BadRequestException(
              "CSV содержит больше " + properties.importLimits().maxRows() + " строк");
        }
        try {
          ParsedRow row = toRow(record, rowNumber);
          Set<ConstraintViolation<SurveyRequest>> violations = validator.validate(row.request());
          if (!violations.isEmpty()) {
            for (ConstraintViolation<SurveyRequest> violation : violations) {
              issues.add(
                  new RowIssue(
                      rowNumber, violation.getPropertyPath().toString(), violation.getMessage()));
            }
            continue;
          }
          String key = row.request().externalId().toLowerCase(Locale.ROOT);
          if (!externalIdsInFile.add(key)) {
            issues.add(new RowIssue(rowNumber, "externalId", "Дубликат externalId внутри файла"));
            continue;
          }
          var existing = surveys.findByExternalIdIgnoreCase(row.request().externalId());
          if (mode == ImportMode.CREATE_ONLY && existing.isPresent()) {
            issues.add(new RowIssue(rowNumber, "externalId", "Запись уже существует"));
            continue;
          }
          if (existing.isEmpty() && row.request().status() != SurveyStatus.DRAFT) {
            issues.add(new RowIssue(rowNumber, "status", "Новый опрос должен быть черновиком"));
            continue;
          }
          validRows.add(row);
        } catch (RuntimeException ex) {
          issues.add(new RowIssue(rowNumber, "row", SurveyService.rowError(ex)));
        }
      }
    } catch (IOException ex) {
      throw new BadRequestException("Не удалось прочитать CSV в UTF-8");
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Некорректная структура CSV: " + ex.getMessage());
    }
    return new ParsedFile(total, List.copyOf(validRows), List.copyOf(issues));
  }

  private ParsedRow toRow(CSVRecord record, long rowNumber) {
    String externalId = required(record, "externalId");
    String categoryCode = required(record, "category");
    SurveyCategory category =
        categoryCode == null
            ? null
            : categories
                .findByCodeIgnoreCase(categoryCode)
                .orElseThrow(
                    () -> new BadRequestException("Категория не найдена: " + categoryCode));
    if (category != null && !category.isActive())
      throw new BadRequestException("Категория неактивна: " + categoryCode);

    SurveyRequest request =
        new SurveyRequest(
            externalId,
            required(record, "title"),
            nullable(record, "description"),
            category == null ? null : category.getId(),
            parseStatus(required(record, "status")),
            parseGrade(nullable(record, "responseTarget")),
            parseBoolean(nullable(record, "anonymous")),
            parseTags(nullable(record, "tags")),
            null,
            parseQuestions(required(record, "questions")));
    SurveyWorkflowService.validate(request.questions());
    return new ParsedRow(rowNumber, request);
  }

  private List<survey.backend.dto.SurveyDtos.QuestionDraft> parseQuestions(String value) {
    try {
      return json.readValue(value, new com.fasterxml.jackson.core.type.TypeReference<>() {});
    } catch (java.io.IOException ex) {
      throw new BadRequestException("Некорректный JSON вопросов");
    }
  }

  private static void validateHeaders(Map<String, Integer> actual) {
    for (String header : HEADERS) {
      if (!actual.containsKey(header))
        throw new BadRequestException("Отсутствует колонка: " + header);
    }
  }

  private static String required(CSVRecord record, String field) {
    String value = nullable(record, field);
    if (value == null) throw new BadRequestException("Не заполнено поле " + field);
    return value;
  }

  private static String nullable(CSVRecord record, String field) {
    String value = record.get(field);
    if (value == null) return null;
    value = value.replace("\ufeff", "").trim();
    return value.isEmpty() ? null : value;
  }

  private static BigDecimal parseGrade(String value) {
    if (value == null) return null;
    try {
      return new BigDecimal(value.replace(',', '.'));
    } catch (NumberFormatException ex) {
      throw new BadRequestException("Некорректный responseTarget");
    }
  }

  private static boolean parseBoolean(String value) {
    if (value == null) return false;
    return switch (value.toLowerCase(Locale.ROOT)) {
      case "true", "1", "yes", "да" -> true;
      case "false", "0", "no", "нет" -> false;
      default -> throw new BadRequestException("anonymous принимает true/false или да/нет");
    };
  }

  private static SurveyStatus parseStatus(String value) {
    try {
      return SurveyStatus.valueOf(value.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new BadRequestException("Статус: DRAFT, ACTIVE, CLOSED");
    }
  }

  private static Set<String> parseTags(String value) {
    if (value == null) return Set.of();
    LinkedHashSet<String> tags = new LinkedHashSet<>();
    Arrays.stream(value.split("\\|"))
        .map(String::trim)
        .filter(v -> !v.isEmpty())
        .map(v -> v.toLowerCase(Locale.ROOT))
        .forEach(tags::add);
    return tags;
  }

  private static String safeCell(Object value) {
    if (value == null) return "";
    String cell = String.valueOf(value);
    if (!cell.isEmpty() && "=+-@\t\r".indexOf(cell.charAt(0)) >= 0) return "'" + cell;
    return cell;
  }

  private record ParsedRow(long rowNumber, SurveyRequest request) {}

  private record ParsedFile(int totalRows, List<ParsedRow> rows, List<RowIssue> issues) {}
}
