package survey.backend.controller;

import jakarta.validation.Valid;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import survey.backend.dto.SurveyDtos.QuestionDraft;
import survey.backend.service.SurveyWorkflowService;

@io.swagger.v3.oas.annotations.security.SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/surveys/{id}")
public class SurveyWorkflowController {
  final SurveyWorkflowService service;

  public SurveyWorkflowController(SurveyWorkflowService s) {
    service = s;
  }

  @GetMapping("/questions")
  public Object questions(@PathVariable UUID id) {
    return service.questions(id);
  }

  @PutMapping("/questions")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public ResponseEntity<Void> replace(
      @PathVariable UUID id, @Valid @RequestBody List<QuestionDraft> questions) {
    service.replace(id, questions);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/answers")
  public ResponseEntity<Void> submit(
      @PathVariable UUID id, @RequestBody List<SurveyWorkflowService.Answer> answers) {
    service.submit(id, answers);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/results")
  public Object results(@PathVariable UUID id) {
    return service.results(id);
  }
}
