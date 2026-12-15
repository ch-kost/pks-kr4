package survey.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** Категория, на которую ссылаются карточки опросов. */
@Entity
@Table(name = "survey_category")
public class SurveyCategory extends AuditedVersionedEntity {
  @Id private UUID id;

  @Column(nullable = false, unique = true, length = 50)
  private String code;

  @Column(length = 200)
  private String name;

  @Column(name = "campaign_year")
  private Integer campaignYear;

  @Column(nullable = false)
  private boolean active = true;

  protected SurveyCategory() {}

  public SurveyCategory(UUID id, String code, String name, Integer campaignYear) {
    this.id = id;
    this.code = code;
    this.name = name;
    this.campaignYear = campaignYear;
  }

  public UUID getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public void setCode(String code) {
    this.code = code;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public Integer getCampaignYear() {
    return campaignYear;
  }

  public void setCampaignYear(Integer campaignYear) {
    this.campaignYear = campaignYear;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
