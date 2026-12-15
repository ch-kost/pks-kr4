package survey.backend.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import survey.backend.domain.SurveyCategory;
import survey.backend.dto.CategoryDtos.CategoryRequest;
import survey.backend.dto.CategoryDtos.CategoryResponse;
import survey.backend.error.BadRequestException;
import survey.backend.error.ConflictException;
import survey.backend.error.NotFoundException;
import survey.backend.repository.SurveyCategoryRepository;

/** Прикладные операции над категориями опросов. */
@Service
public class CategoryService {
  private final SurveyCategoryRepository categories;
  private final AuditService audit;

  public CategoryService(SurveyCategoryRepository categories, AuditService audit) {
    this.categories = categories;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<CategoryResponse> list(boolean activeOnly) {
    return (activeOnly
            ? categories.findByActiveTrueOrderByCodeAsc()
            : categories.findAllByOrderByCodeAsc())
        .stream().map(CategoryService::toResponse).toList();
  }

  @Transactional
  public CategoryResponse create(CategoryRequest request) {
    String code = normalizeCode(request.code());
    if (categories.existsByCodeIgnoreCase(code))
      throw new ConflictException("Категория с таким кодом уже существует");
    SurveyCategory category =
        new SurveyCategory(
            UUID.randomUUID(), code, normalizeNullable(request.name()), request.campaignYear());
    if (request.active() != null) category.setActive(request.active());
    category = categories.saveAndFlush(category);
    audit.record(
        "CATEGORY_CREATED", "CATEGORY", category.getId(), "Создана категория " + code, Map.of());
    categories.flush();
    return toResponse(category);
  }

  @Transactional
  public CategoryResponse update(UUID id, CategoryRequest request) {
    SurveyCategory category = require(id);
    if (request.version() == null || request.version() != category.getVersion())
      throw new ConflictException("Категория уже изменена. Обновите список");
    String code = normalizeCode(request.code());
    categories
        .findByCodeIgnoreCase(code)
        .filter(other -> !other.getId().equals(id))
        .ifPresent(
            other -> {
              throw new ConflictException("Категория с таким кодом уже существует");
            });
    category.setCode(code);
    category.setName(normalizeNullable(request.name()));
    category.setCampaignYear(request.campaignYear());
    if (request.active() != null) category.setActive(request.active());
    audit.record("CATEGORY_UPDATED", "CATEGORY", id, "Изменена категория " + code, Map.of());
    categories.flush();
    return toResponse(category);
  }

  @Transactional
  public CategoryResponse setActive(UUID id, boolean active, long version) {
    SurveyCategory category = require(id);
    if (version != category.getVersion())
      throw new ConflictException("Категория уже изменена. Обновите список");
    category.setActive(active);
    audit.record(
        active ? "CATEGORY_ACTIVATED" : "CATEGORY_DEACTIVATED",
        "CATEGORY",
        id,
        (active ? "Активирована" : "Деактивирована") + " категория " + category.getCode(),
        Map.of());
    categories.flush();
    return toResponse(category);
  }

  private SurveyCategory require(UUID id) {
    return categories.findById(id).orElseThrow(() -> new NotFoundException("Категория не найдена"));
  }

  private static CategoryResponse toResponse(SurveyCategory category) {
    return new CategoryResponse(
        category.getId(),
        category.getCode(),
        category.getName(),
        category.getCampaignYear(),
        category.isActive(),
        category.getCreatedAt(),
        category.getUpdatedAt(),
        category.getVersion());
  }

  private static String normalizeCode(String value) {
    if (value == null || value.isBlank()) throw new BadRequestException("Код категории обязателен");
    return value.trim().replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
  }

  private static String normalizeNullable(String value) {
    return value == null || value.isBlank() ? null : value.trim().replaceAll("\\s+", " ");
  }
}
