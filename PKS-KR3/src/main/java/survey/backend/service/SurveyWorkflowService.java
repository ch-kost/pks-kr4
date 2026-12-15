package survey.backend.service;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import survey.backend.domain.*;
import survey.backend.dto.SurveyDtos.QuestionDraft;
import survey.backend.error.*;
import survey.backend.repository.*;
import survey.backend.security.CurrentUserService;

@Service
public class SurveyWorkflowService {
  final SurveyWorkflowRepository rows;
  final SurveyRepository surveys;
  final CurrentUserService current;
  final AuditService audit;

  public SurveyWorkflowService(
      SurveyWorkflowRepository r, SurveyRepository s, CurrentUserService c, AuditService a) {
    rows = r;
    surveys = s;
    current = c;
    audit = a;
  }

  public static void validate(List<QuestionDraft> qs) {
    if (qs == null || qs.isEmpty() || qs.size() > 5)
      throw new BadRequestException("Нужны 1–5 вопросов");
    for (var q : qs) {
      if (q == null
          || q.text() == null
          || q.text().isBlank()
          || q.text().length() > 2000
          || q.options() == null
          || q.options().size() < 2
          || q.options().size() > 10)
        throw new BadRequestException("Проверьте вопрос и 2–10 вариантов");
      Set<String> set = new HashSet<>();
      for (String x : q.options())
        if (x == null
            || x.isBlank()
            || x.length() > 300
            || !set.add(x.strip().toLowerCase(Locale.ROOT)))
          throw new BadRequestException("Варианты обязательны и не должны повторяться");
    }
  }

  @Transactional
  public void replace(UUID id, List<QuestionDraft> qs) {
    validate(qs);
    rows.lock(id);
    var s = surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
    if (s.getStatus() != SurveyStatus.DRAFT || s.isArchived())
      throw new ConflictException("Вопросы меняются только у активного черновика");
    long n = rows.legacy(id);
    rows.clear(n);
    int p = 1;
    for (var q : qs)
      rows.question(n, p++, q.text().strip(), q.options().stream().map(String::strip).toList());
    audit.record("SURVEY_QUESTIONS", "SURVEY", id, "Изменены вопросы", Map.of());
  }

  @Transactional(readOnly = true)
  public List<QuestionDraft> questionDrafts(UUID id) {
    Map<Long, QuestionDraft> drafts = new LinkedHashMap<>();
    for (var row : rows.questions(rows.legacy(id))) {
      long questionId = ((Number) row[0]).longValue();
      var draft = drafts.computeIfAbsent(questionId,
          key -> new QuestionDraft((String) row[2], new ArrayList<>()));
      draft.options().add((String) row[4]);
    }
    return List.copyOf(drafts.values());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> questions(UUID id) {
    surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
    Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
    for (var row : rows.questions(rows.legacy(id))) {
      long q = ((Number) row[0]).longValue();
      var entry =
          result.computeIfAbsent(
              q,
              k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", q);
                m.put("position", row[1]);
                m.put("text", row[2]);
                m.put("options", new ArrayList<>());
                return m;
              });
      ((List<Object>) entry.get("options")).add(Map.of("id", row[3], "text", row[4]));
    }
    return new ArrayList<>(result.values());
  }

  public record Answer(Long questionId, Long optionId) {}

  @Transactional
  public void submit(UUID id, List<Answer> answers) {
    rows.lock(id);
    var s = surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
    if (s.getStatus() != SurveyStatus.ACTIVE || s.isArchived())
      throw new ConflictException("Опрос не принимает ответы");
    long n = rows.legacy(id), user = current.requireEntity().getLegacyId();
    if (rows.voted(n, user)) throw new ConflictException("Вы уже прошли этот опрос");
    Map<Long, Set<Long>> allowed = new LinkedHashMap<>();
    for (var row : rows.questions(n))
      allowed
          .computeIfAbsent(((Number) row[0]).longValue(), k -> new HashSet<>())
          .add(((Number) row[3]).longValue());
    if (answers == null || answers.size() != allowed.size() || allowed.isEmpty())
      throw new BadRequestException("Ответьте на все вопросы");
    Set<Long> seen = new HashSet<>();
    for (var a : answers)
      if (a == null
          || a.questionId() == null
          || a.optionId() == null
          || !seen.add(a.questionId())
          || !allowed.getOrDefault(a.questionId(), Set.of()).contains(a.optionId()))
        throw new BadRequestException("Некорректный ответ");
    for (var a : answers) rows.answer(n, user, a.questionId(), a.optionId());
    audit.record("SURVEY_ANSWERED", "SURVEY", id, "Опрос пройден", Map.of());
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> results(UUID id) {
    surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
    return rows.results(rows.legacy(id)).stream()
        .map(
            r ->
                Map.<String, Object>of(
                    "questionId",
                    r[0],
                    "position",
                    r[1],
                    "question",
                    r[2],
                    "optionId",
                    r[3],
                    "option",
                    r[4],
                    "answers",
                    r[5]))
        .toList();
  }
}
