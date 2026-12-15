package survey.backend.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import survey.backend.domain.UserAccount;
import survey.backend.repository.UserAccountRepository;

/**
 * Управляет блокировкой перебора пароля.
 *
 * <p>Неудачная попытка записывается в отдельной транзакции, чтобы откат основного запроса не
 * сбрасывал счётчик попыток входа.
 */
@Service
public class LoginAttemptService {
  private static final int MAX_FAILURES = 5;
  private final AuditService audit;
  private final UserAccountRepository users;

  public LoginAttemptService(UserAccountRepository users, AuditService audit) {
    this.users = users;
    this.audit = audit;
  }

  /** Фиксирует неудачу и включает временную блокировку после порога. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordFailure(UUID userId) {
    if (userId != null)
      users
          .findById(userId)
          .ifPresent(
              user -> {
                int failures = user.getFailedLoginAttempts() + 1;
                user.setFailedLoginAttempts(failures);
                if (failures >= MAX_FAILURES) {
                  int multiplier = Math.min(8, failures - MAX_FAILURES + 1);
                  user.setLockedUntil(Instant.now().plus(Duration.ofMinutes(5L * multiplier)));
                }
              });
    audit.record("LOGIN_FAILED", "USER", userId, "Неудачная попытка входа", java.util.Map.of());
  }

  /** Сбрасывает счётчик только после успешной проверки пароля. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordSuccess(UUID userId) {
    users
        .findById(userId)
        .ifPresent(
            user -> {
              user.setFailedLoginAttempts(0);
              user.setLockedUntil(null);
            });
  }

  /** Проверяет, действует ли блокировка. */
  public boolean isLocked(UserAccount user) {
    return user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now());
  }
}
