package survey.backend.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import survey.backend.domain.SurveyCategory;

/** Persistence gateway for study categories. */
public interface SurveyCategoryRepository extends JpaRepository<SurveyCategory, UUID> {
  Optional<SurveyCategory> findByCodeIgnoreCase(String code);

  boolean existsByCodeIgnoreCase(String code);

  List<SurveyCategory> findAllByOrderByCodeAsc();

  List<SurveyCategory> findByActiveTrueOrderByCodeAsc();
}
