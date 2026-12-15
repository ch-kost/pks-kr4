package survey.backend.domain;

/** Рассчитанный уровень академического риска. */
public enum ReadinessLevel {
  /** Риск не рассчитывается для завершённого/прекращённого обучения. */
  NOT_APPLICABLE,
  LOW,
  MEDIUM,
  HIGH,
  CRITICAL
}
