package survey.backend.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import survey.backend.domain.Survey;
import survey.backend.domain.SurveyStatus;

/** Persistence gateway for surveys, smart specifications and compact analytics. */
public interface SurveyRepository
    extends JpaRepository<Survey, UUID>, JpaSpecificationExecutor<Survey> {
  boolean existsByExternalIdIgnoreCase(String externalId);

  boolean existsByExternalIdIgnoreCaseAndIdNot(String externalId, UUID id);

  Optional<Survey> findByExternalIdIgnoreCase(String externalId);

  long countByArchivedFalse();

  long countByArchivedTrue();

  long countByArchivedFalseAndAnonymousTrue();

  long countByArchivedFalseAndStatus(SurveyStatus status);

  @Query(
      "select coalesce(avg(s.responseTarget), 0) from Survey s where s.archived = false and"
          + " s.responseTarget is not null")
  BigDecimal responseTargetForActive();

  @Query(
      "select coalesce(g.code, 'Без категории'), count(s) from Survey s left join s.category g "
          + "where s.archived = false group by g.code order by count(s) desc")
  List<Object[]> countActiveByGroup();

  @Query(
      "select s.status, count(s) from Survey s where s.archived = false group by s.status order by"
          + " count(s) desc")
  List<Object[]> countActiveByStatus();

  @Query(
      "select s.readinessLevel, count(s) from Survey s where s.archived = false group by"
          + " s.readinessLevel order by count(s) desc")
  List<Object[]> countActiveByReadiness();
}
