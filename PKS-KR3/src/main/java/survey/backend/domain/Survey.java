package survey.backend.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Основная доменная сущность опроса.
 *
 * <p>Обычное удаление реализовано через архивирование, поэтому история и связанные записи остаются
 * доступными для восстановления.
 */
@Entity
@Table(name = "surveys")
public class Survey extends AuditedVersionedEntity {
  @Id
  @Column(name = "uuid")
  private UUID id;

  @Column(name = "id", insertable = false, updatable = false)
  private Long legacyId;

  public Long getLegacyId() {
    return legacyId;
  }

  @Column(name = "author_id", nullable = false)
  private Long authorId;

  @Column(name = "external_id", unique = true, length = 100)
  private String externalId;

  @Column(name = "title", nullable = false, length = 200)
  private String title;

  @Column(name = "description", nullable = false, length = 2000)
  private String description;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "category_id")
  private SurveyCategory category;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private SurveyStatus status = SurveyStatus.DRAFT;

  @Column(name = "response_target", precision = 5, scale = 2)
  private BigDecimal responseTarget;

  @Column(name = "anonymous", nullable = false)
  private boolean anonymous;

  @Enumerated(EnumType.STRING)
  @Column(name = "readiness_level", nullable = false, length = 32)
  private ReadinessLevel readinessLevel = ReadinessLevel.LOW;

  @Column(nullable = false)
  private boolean archived;

  @Column(name = "archived_at")
  private Instant archivedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "archived_by")
  private UserAccount archivedBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by")
  private UserAccount createdBy;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "updated_by")
  private UserAccount updatedBy;

  @ElementCollection(fetch = FetchType.LAZY)
  @CollectionTable(name = "survey_tag", joinColumns = @JoinColumn(name = "survey_id"))
  @Column(name = "tag", nullable = false, length = 50)
  private Set<String> tags = new LinkedHashSet<>();

  protected Survey() {}

  public Survey(UUID id, String title, String description, UserAccount creator) {
    this.id = id;
    this.title = title;
    this.description = description;
    this.authorId = creator.getLegacyId();
    this.createdBy = creator;
    this.updatedBy = creator;
  }

  public UUID getId() {
    return id;
  }

  public String getExternalId() {
    return externalId;
  }

  public void setExternalId(String externalId) {
    this.externalId = externalId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public SurveyCategory getCategory() {
    return category;
  }

  public void setCategory(SurveyCategory category) {
    this.category = category;
  }

  public SurveyStatus getStatus() {
    return status;
  }

  public void setStatus(SurveyStatus status) {
    this.status = status;
  }

  public BigDecimal getResponseTarget() {
    return responseTarget;
  }

  public void setResponseTarget(BigDecimal responseTarget) {
    this.responseTarget = responseTarget;
  }

  public boolean isAnonymous() {
    return anonymous;
  }

  public void setAnonymous(boolean anonymous) {
    this.anonymous = anonymous;
  }

  public ReadinessLevel getReadinessLevel() {
    return readinessLevel;
  }

  public void setReadinessLevel(ReadinessLevel readinessLevel) {
    this.readinessLevel = readinessLevel;
  }

  public boolean isArchived() {
    return archived;
  }

  public void setArchived(boolean archived) {
    this.archived = archived;
  }

  public Instant getArchivedAt() {
    return archivedAt;
  }

  public void setArchivedAt(Instant archivedAt) {
    this.archivedAt = archivedAt;
  }

  public UserAccount getArchivedBy() {
    return archivedBy;
  }

  public void setArchivedBy(UserAccount archivedBy) {
    this.archivedBy = archivedBy;
  }

  public UserAccount getCreatedBy() {
    return createdBy;
  }

  public UserAccount getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(UserAccount updatedBy) {
    this.updatedBy = updatedBy;
  }

  public Set<String> getTags() {
    return tags;
  }

  public void setTags(Set<String> tags) {
    this.tags = new LinkedHashSet<>(tags);
  }
}
