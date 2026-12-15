package survey.backend.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import survey.backend.domain.Role;
import survey.backend.domain.Survey;
import survey.backend.domain.SurveyNote;
import survey.backend.domain.UserAccount;
import survey.backend.dto.NoteDtos.NoteRequest;
import survey.backend.dto.NoteDtos.NoteResponse;
import survey.backend.error.ConflictException;
import survey.backend.error.NotFoundException;
import survey.backend.repository.SurveyNoteRepository;
import survey.backend.repository.SurveyRepository;
import survey.backend.security.CurrentUserService;

/** Управляет заметками и авторскими правами на их изменение. */
@Service
public class NoteService {
  private final SurveyNoteRepository notes;
  private final SurveyRepository surveys;
  private final CurrentUserService currentUser;
  private final AuditService audit;

  public NoteService(
      SurveyNoteRepository notes,
      SurveyRepository surveys,
      CurrentUserService currentUser,
      AuditService audit) {
    this.notes = notes;
    this.surveys = surveys;
    this.currentUser = currentUser;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<NoteResponse> list(UUID surveyId) {
    requireSurvey(surveyId);
    return notes.findBySurveyIdOrderByPinnedDescCreatedAtDesc(surveyId).stream()
        .map(NoteService::toResponse)
        .toList();
  }

  @Transactional
  public NoteResponse create(UUID surveyId, NoteRequest request) {
    Survey survey = requireSurvey(surveyId);
    UserAccount actor = currentUser.requireEntity();
    SurveyNote note =
        new SurveyNote(UUID.randomUUID(), survey, actor, request.body().trim(), request.pinned());
    note = notes.saveAndFlush(note);
    audit.record(
        "NOTE_CREATED",
        "SURVEY_NOTE",
        note.getId(),
        "Добавлена заметка к опросу",
        Map.of("surveyId", surveyId));
    notes.flush();
    return toResponse(note);
  }

  @Transactional
  public NoteResponse update(UUID surveyId, UUID noteId, NoteRequest request) {
    SurveyNote note = requireNote(surveyId, noteId);
    UserAccount actor = currentUser.requireEntity();
    assertOwnerOrAdmin(note, actor);
    if (request.version() == null || request.version() != note.getVersion())
      throw new ConflictException("Заметка уже изменена. Обновите данные");
    note.setBody(request.body().trim());
    note.setPinned(request.pinned());
    audit.record(
        "NOTE_UPDATED", "SURVEY_NOTE", noteId, "Изменена заметка", Map.of("surveyId", surveyId));
    notes.flush();
    return toResponse(note);
  }

  @Transactional
  public void delete(UUID surveyId, UUID noteId) {
    SurveyNote note = requireNote(surveyId, noteId);
    UserAccount actor = currentUser.requireEntity();
    assertOwnerOrAdmin(note, actor);
    notes.delete(note);
    audit.record(
        "NOTE_DELETED", "SURVEY_NOTE", noteId, "Удалена заметка", Map.of("surveyId", surveyId));
  }

  private Survey requireSurvey(UUID id) {
    return surveys.findById(id).orElseThrow(() -> new NotFoundException("Опрос не найден"));
  }

  private SurveyNote requireNote(UUID surveyId, UUID noteId) {
    SurveyNote note =
        notes.findById(noteId).orElseThrow(() -> new NotFoundException("Заметка не найдена"));
    if (!note.getSurvey().getId().equals(surveyId))
      throw new NotFoundException("Заметка не найдена");
    return note;
  }

  private static void assertOwnerOrAdmin(SurveyNote note, UserAccount actor) {
    if (!note.getAuthor().getId().equals(actor.getId()) && !actor.getRoles().contains(Role.ADMIN)) {
      throw new AccessDeniedException("Only note author or administrator can modify it");
    }
  }

  private static NoteResponse toResponse(SurveyNote note) {
    return new NoteResponse(
        note.getId(),
        note.getSurvey().getId(),
        note.getAuthor().getId(),
        note.getAuthor().getDisplayName(),
        note.getBody(),
        note.isPinned(),
        note.getCreatedAt(),
        note.getUpdatedAt(),
        note.getVersion());
  }
}
