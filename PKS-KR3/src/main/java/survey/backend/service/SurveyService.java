package survey.backend.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import survey.backend.config.AppProperties;
import survey.backend.domain.Survey;
import survey.backend.domain.SurveyCategory;
import survey.backend.domain.SurveyStatus;
import survey.backend.domain.UserAccount;
import survey.backend.dto.SurveyDtos.BulkAction;
import survey.backend.dto.SurveyDtos.BulkFailure;
import survey.backend.dto.SurveyDtos.BulkRequest;
import survey.backend.dto.SurveyDtos.BulkResult;
import survey.backend.dto.SurveyDtos.SurveyRequest;
import survey.backend.dto.SurveyDtos.SurveyResponse;
import survey.backend.error.BadRequestException;
import survey.backend.error.ConflictException;
import survey.backend.error.NotFoundException;
import survey.backend.filter.SmartFilterParser;
import survey.backend.filter.SurveyFilter;
import survey.backend.filter.SurveySpecifications;
import survey.backend.repository.SurveyCategoryRepository;
import survey.backend.repository.SurveyNoteRepository;
import survey.backend.repository.SurveyRepository;
import survey.backend.security.CurrentUserService;

/** Основной прикладной сервис карточек опросов. */
@Service
public class SurveyService {
  private final SurveyWorkflowService workflow;
  private final SurveyRepository surveys;
  private final SurveyNoteRepository notes;
  private final SurveyCategoryRepository categories;
  private final CurrentUserService currentUser;
  private final SmartFilterParser parser;
  private final SurveyMapper mapper;
  private final ReadinessCalculator readinessCalculator;
  private final AuditService audit;
  private final AppProperties properties;
  private final TransactionTemplate transactions;

  public SurveyService(
      SurveyWorkflowService workflow,
      SurveyRepository surveys,
      SurveyNoteRepository notes,
      SurveyCategoryRepository categories,
      CurrentUserService currentUser,
      SmartFilterParser parser,
      SurveyMapper mapper,
      ReadinessCalculator readinessCalculator,
      AuditService audit,
      AppProperties properties, PlatformTransactionManager transactionManager) {
    this.workflow = workflow;
    this.surveys = surveys;
    this.notes = notes;
    this.categories = categories;
    this.currentUser = currentUser;
    this.parser = parser;
    this.mapper = mapper;
    this.readinessCalculator = readinessCalculator;
    this.audit = audit;
    this.properties = properties;
    this.transactions = new TransactionTemplate(transactionManager);
  }

  /** Выполняет безопасный умный поиск с пагинацией. */
  @Transactional(readOnly = true)
  public Page<SurveyResponse> search(String query, Pageable pageable) {
    SurveyFilter filter = parser.parse(query);
    return surveys.findAll(SurveySpecifications.from(filter), pageable).map(mapper::toResponse);
  }

  /** Возвращает одну карточку независимо от архивного статуса. */
  @Transactional(readOnly = true)
  public SurveyResponse get(UUID id) {
    return mapper.toResponse(require(id));
  }

  /** Создаёт карточку и рассчитывает риск на сервере. */
  @Transactional
  public SurveyResponse create(SurveyRequest request) {
    SurveyWorkflowService.validate(request.questions());
    if (request.status() != SurveyStatus.DRAFT)
      throw new BadRequestException("Новый опрос — черновик");
    UserAccount actor = currentUser.requireEntity();
    validateExternalId(request.externalId(), null);
    Survey survey =
        new Survey(
            UUID.randomUUID(),
            normalizeRequired(request.title()),
            request.description() == null ? "" : request.description().strip(),
            actor);
    apply(survey, request, actor);
    survey = surveys.saveAndFlush(survey);
    workflow.replace(survey.getId(), request.questions());
    audit.record(
        "SURVEY_CREATED",
        "SURVEY",
        survey.getId(),
        "Создана карточка опроса " + displayName(survey),
        Map.of());
    surveys.flush();
    return mapper.toResponse(survey);
  }

  /** Изменяет карточку только при совпадении optimistic version. */
  @Transactional
  public SurveyResponse update(UUID id, SurveyRequest request) {
    Survey survey = require(id);
    verifyVersion(request.version(), survey.getVersion());
    validateExternalId(request.externalId(), id);
    UserAccount actor = currentUser.requireEntity();
    apply(survey, request, actor);
    audit.record(
        "SURVEY_UPDATED",
        "SURVEY",
        id,
        "Изменена карточка опроса " + displayName(survey),
        Map.of("version", survey.getVersion()));
    surveys.flush();
    return mapper.toResponse(survey);
  }

  /** Архивирует карточку вместо физического удаления. */
  @Transactional
  public SurveyResponse archive(UUID id) {
    Survey survey = require(id);
    archiveInternal(survey, currentUser.requireEntity());
    audit.record("SURVEY_ARCHIVED", "SURVEY", id, "Карточка опроса перемещена в архив", Map.of());
    surveys.flush();
    return mapper.toResponse(survey);
  }

  /** Возвращает карточку из архива. */
  @Transactional
  public SurveyResponse restore(UUID id) {
    Survey survey = require(id);
    survey.setArchived(false);
    survey.setArchivedAt(null);
    survey.setArchivedBy(null);
    survey.setUpdatedBy(currentUser.requireEntity());
    audit.record(
        "SURVEY_RESTORED", "SURVEY", id, "Карточка опроса восстановлена из архива", Map.of());
    surveys.flush();
    return mapper.toResponse(survey);
  }

  /** Безвозвратно удаляет запись только при включённом feature flag и явном подтверждении. */
  @Transactional
  public void permanentDelete(UUID id, String confirmation) {
    if (!properties.permanentDeleteEnabled()) {
      throw new BadRequestException("Безвозвратное удаление отключено конфигурацией сервера");
    }
    if (!"PERMANENTLY_DELETE".equals(confirmation)) {
      throw new BadRequestException(
          "Для удаления требуется заголовок X-Confirm-Delete: PERMANENTLY_DELETE");
    }
    Survey survey = require(id);
    if (!survey.isArchived()) throw new ConflictException("Сначала архивируйте опрос");
    String name = displayName(survey);
    surveys.delete(survey);
    audit.record(
        "SURVEY_PERMANENTLY_DELETED",
        "SURVEY",
        id,
        "Безвозвратно удалена карточка " + name,
        Map.of());
  }

  /** Выполняет ограниченную массовую операцию и сообщает ошибки отдельных UUID. */
  public BulkResult bulk(BulkRequest request) {
    validateBulkRequest(request);
    int succeeded = 0;
    var failures = new ArrayList<BulkFailure>();
    for (UUID id : request.ids()) {
      try {
        transactions.executeWithoutResult(transaction -> {
          applyBulk(require(id), request, currentUser.requireEntity());
          audit.record("SURVEY_BULK_" + request.action().name(), "SURVEY", id,
              "Изменён опрос в массовой операции", Map.of());
        });
        succeeded++;
      } catch (RuntimeException ex) {
        failures.add(new BulkFailure(id, rowError(ex)));
      }
    }
    audit.record(
        "SURVEY_BULK_" + request.action().name(),
        "SURVEY",
        null,
        "Выполнена массовая операция",
        Map.of("requested", request.ids().size(), "succeeded", succeeded));
    return new BulkResult(request.ids().size(), succeeded, failures);
  }

  static String rowError(RuntimeException ex) {
    return ex instanceof BadRequestException || ex instanceof ConflictException || ex instanceof NotFoundException
        ? ex.getMessage() : "Не удалось сохранить запись. Проверьте актуальность данных.";
  }

  /** Применяет отдельную строку импорта в своей транзакции. */
  @Transactional
  public boolean upsertFromImport(SurveyRequest request, boolean createOnly) {
    Survey existing = surveys.findByExternalIdIgnoreCase(request.externalId()).orElse(null);
    if (existing != null && createOnly) throw new ConflictException("Запись уже существует");
    UserAccount actor = currentUser.requireEntity();
    SurveyWorkflowService.validate(request.questions());
    if (existing == null) {
      if (request.status() != SurveyStatus.DRAFT)
        throw new BadRequestException("Импорт новых опросов только в DRAFT");
      Survey created =
          new Survey(
              UUID.randomUUID(),
              normalizeRequired(request.title()),
              request.description() == null ? "" : request.description().strip(),
              actor);
      apply(created, request, actor);
      created = surveys.saveAndFlush(created);
      workflow.replace(created.getId(), request.questions());
      return true;
    }
    SurveyWorkflowService.validate(request.questions());
    var currentQuestions = workflow.questionDrafts(existing.getId());
    if (!currentQuestions.equals(request.questions())) workflow.replace(existing.getId(), request.questions());
    apply(existing, request, actor);
    return false;
  }

  private void apply(Survey survey, SurveyRequest request, UserAccount actor) {
    survey.setExternalId(normalizeNullable(request.externalId()));
    if (survey.getCreatedAt() != null
        && survey.getStatus() != SurveyStatus.DRAFT
        && (!survey.getTitle().equals(request.title().strip())
            || !survey
                .getDescription()
                .equals(request.description() == null ? "" : request.description().strip())))
      throw new ConflictException("Название и описание меняются только в черновике");
    if (survey.getStatus() != request.status()
        && !(survey.getStatus() == SurveyStatus.DRAFT && request.status() == SurveyStatus.ACTIVE)
        && !(survey.getStatus() == SurveyStatus.ACTIVE && request.status() == SurveyStatus.CLOSED))
      throw new ConflictException("Переходы: DRAFT → ACTIVE → CLOSED");
    if (request.status() == SurveyStatus.ACTIVE
        && survey.getStatus() != SurveyStatus.ACTIVE
        && workflow.questions(survey.getId()).isEmpty())
      throw new BadRequestException("Добавьте вопросы перед публикацией");
    survey.setTitle(normalizeRequired(request.title()));
    survey.setDescription(request.description() == null ? "" : request.description().strip());
    survey.setCategory(resolveGroup(request.categoryId()));
    survey.setStatus(request.status());
    survey.setResponseTarget(request.responseTarget());
    survey.setAnonymous(request.anonymous());
    survey.setTags(normalizeTags(request.tags()));
    survey.setReadinessLevel(
        readinessCalculator.calculate(
            request.status(), request.responseTarget(), request.anonymous()));
    survey.setUpdatedBy(actor);
  }

  private void applyBulk(Survey survey, BulkRequest request, UserAccount actor) {
    switch (request.action()) {
      case ARCHIVE -> archiveInternal(survey, actor);
      case RESTORE -> {
        survey.setArchived(false);
        survey.setArchivedAt(null);
        survey.setArchivedBy(null);
        survey.setUpdatedBy(actor);
      }
      case SET_STATUS -> {
        if (survey.getStatus() != request.status()
            && !(survey.getStatus() == SurveyStatus.DRAFT
                && request.status() == SurveyStatus.ACTIVE)
            && !(survey.getStatus() == SurveyStatus.ACTIVE
                && request.status() == SurveyStatus.CLOSED))
          throw new ConflictException("Недопустимый переход статуса");
        if (request.status() == SurveyStatus.ACTIVE && workflow.questions(survey.getId()).isEmpty())
          throw new BadRequestException("Нет вопросов");
        survey.setStatus(request.status());
        survey.setReadinessLevel(
            readinessCalculator.calculate(
                survey.getStatus(), survey.getResponseTarget(), survey.isAnonymous()));
        survey.setUpdatedBy(actor);
      }
      case ADD_TAG -> {
        Set<String> tags = new LinkedHashSet<>(survey.getTags());
        tags.add(normalizeTag(request.tag()));
        if (tags.size() > 20) throw new BadRequestException("Допустимо не более 20 тегов");
        survey.setTags(tags);
        survey.setUpdatedBy(actor);
      }
      case REMOVE_TAG -> {
        Set<String> tags = new LinkedHashSet<>(survey.getTags());
        tags.remove(normalizeTag(request.tag()));
        survey.setTags(tags);
        survey.setUpdatedBy(actor);
      }
    }
  }

  private static void validateBulkRequest(BulkRequest request) {
    if (request.action() == BulkAction.SET_STATUS && request.status() == null) {
      throw new BadRequestException("Для SET_STATUS требуется status");
    }
    if ((request.action() == BulkAction.ADD_TAG || request.action() == BulkAction.REMOVE_TAG)
        && (request.tag() == null || request.tag().isBlank())) {
      throw new BadRequestException("Для операции с тегом требуется tag");
    }
  }

  private static void archiveInternal(Survey survey, UserAccount actor) {
    survey.setArchived(true);
    survey.setArchivedAt(Instant.now());
    survey.setArchivedBy(actor);
    survey.setUpdatedBy(actor);
  }

  private Survey require(UUID id) {
    return surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
  }

  private SurveyCategory resolveGroup(UUID id) {
    if (id == null) throw new BadRequestException("Выберите категорию опроса");
    SurveyCategory category =
        categories.findById(id).orElseThrow(() -> new BadRequestException("Категория не найдена"));
    if (!category.isActive())
      throw new BadRequestException("Нельзя назначить неактивную категорию");
    return category;
  }

  private void validateExternalId(String externalId, UUID currentId) {
    String normalized = normalizeNullable(externalId);
    if (normalized == null) return;
    boolean exists =
        currentId == null
            ? surveys.existsByExternalIdIgnoreCase(normalized)
            : surveys.existsByExternalIdIgnoreCaseAndIdNot(normalized, currentId);
    if (exists) throw new ConflictException("Внешний идентификатор уже используется");
  }

  private static void verifyVersion(Long requested, long actual) {
    if (requested == null) throw new BadRequestException("Для изменения требуется поле version");
    if (requested != actual)
      throw new ConflictException("Карточка уже изменена. Обновите данные и повторите операцию");
  }

  private static Set<String> normalizeTags(Set<String> tags) {
    if (tags == null) return Set.of();
    LinkedHashSet<String> result = new LinkedHashSet<>();
    for (String tag : tags) result.add(normalizeTag(tag));
    if (result.size() > 20) throw new BadRequestException("Допустимо не более 20 тегов");
    return result;
  }

  private static String normalizeTag(String value) {
    String normalized = normalizeRequired(value).toLowerCase(Locale.ROOT);
    if (normalized.length() > 50) throw new BadRequestException("Тег длиннее 50 символов");
    return normalized;
  }

  private static String normalizeEmail(String value) {
    String normalized = normalizeNullable(value);
    return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
  }

  private static String normalizeRequired(String value) {
    if (value == null || value.trim().isEmpty())
      throw new BadRequestException("Обязательное текстовое поле не заполнено");
    return value.trim().replaceAll("\\s+", " ");
  }

  private static String normalizeNullable(String value) {
    return value == null || value.trim().isEmpty() ? null : value.trim().replaceAll("\\s+", " ");
  }

  private static String displayName(Survey survey) {
    return survey.getDescription() + " " + survey.getTitle();
  }
}
