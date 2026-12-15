package survey.backend.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import survey.backend.domain.SurveyNote;

/** Persistence gateway for survey notes. */
public interface SurveyNoteRepository extends JpaRepository<SurveyNote, UUID> {
  List<SurveyNote> findBySurveyIdOrderByPinnedDescCreatedAtDesc(UUID surveyId);
}
