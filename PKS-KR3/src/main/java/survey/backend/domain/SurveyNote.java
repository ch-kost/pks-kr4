package survey.backend.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

/** Преподавательская заметка, привязанная к карточке опроса. */
@Entity
@Table(name = "survey_note")
public class SurveyNote extends AuditedVersionedEntity {
  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "survey_id", nullable = false)
  private Survey survey;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "author_id", nullable = false)
  private UserAccount author;

  @Column(nullable = false, length = 4000)
  private String body;

  @Column(nullable = false)
  private boolean pinned;

  protected SurveyNote() {}

  public SurveyNote(UUID id, Survey survey, UserAccount author, String body, boolean pinned) {
    this.id = id;
    this.survey = survey;
    this.author = author;
    this.body = body;
    this.pinned = pinned;
  }

  public UUID getId() {
    return id;
  }

  public Survey getSurvey() {
    return survey;
  }

  public UserAccount getAuthor() {
    return author;
  }

  public String getBody() {
    return body;
  }

  public void setBody(String body) {
    this.body = body;
  }

  public boolean isPinned() {
    return pinned;
  }

  public void setPinned(boolean pinned) {
    this.pinned = pinned;
  }
}
