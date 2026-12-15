package survey.backend.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import survey.backend.dto.NoteDtos.NoteRequest;
import survey.backend.dto.NoteDtos.NoteResponse;
import survey.backend.service.NoteService;

/** REST-контур редакторских заметок. */
@RestController
@RequestMapping("/api/surveys/{surveyId}/notes")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
public class NoteController {
  private final NoteService notes;

  public NoteController(NoteService notes) {
    this.notes = notes;
  }

  @GetMapping
  public List<NoteResponse> list(@PathVariable UUID surveyId) {
    return notes.list(surveyId);
  }

  @PostMapping
  public ResponseEntity<NoteResponse> create(
      @PathVariable UUID surveyId, @Valid @RequestBody NoteRequest request) {
    return ResponseEntity.status(201).body(notes.create(surveyId, request));
  }

  @PutMapping("/{noteId}")
  public NoteResponse update(
      @PathVariable UUID surveyId,
      @PathVariable UUID noteId,
      @Valid @RequestBody NoteRequest request) {
    return notes.update(surveyId, noteId, request);
  }

  @DeleteMapping("/{noteId}")
  public ResponseEntity<Void> delete(@PathVariable UUID surveyId, @PathVariable UUID noteId) {
    notes.delete(surveyId, noteId);
    return ResponseEntity.noContent().build();
  }
}
