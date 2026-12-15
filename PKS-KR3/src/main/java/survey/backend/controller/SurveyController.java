package survey.backend.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import survey.backend.dto.ImportDtos.ImportMode;
import survey.backend.dto.ImportDtos.ImportPreview;
import survey.backend.dto.ImportDtos.ImportResult;
import survey.backend.dto.PageResponse;
import survey.backend.dto.SurveyDtos.BulkRequest;
import survey.backend.dto.SurveyDtos.BulkResult;
import survey.backend.dto.SurveyDtos.SurveyRequest;
import survey.backend.dto.SurveyDtos.SurveyResponse;
import survey.backend.service.CsvSurveyService;
import survey.backend.service.SurveyService;
import survey.backend.web.PageableFactory;

/** REST-контур управления опросами. */
@RestController
@RequestMapping("/api/surveys")
@SecurityRequirement(name = "bearerAuth")
public class SurveyController {
  private final SurveyService surveys;
  private final CsvSurveyService csv;
  private final PageableFactory pageableFactory;

  public SurveyController(
      SurveyService surveys, CsvSurveyService csv, PageableFactory pageableFactory) {
    this.surveys = surveys;
    this.csv = csv;
    this.pageableFactory = pageableFactory;
  }

  @GetMapping
  @PreAuthorize("hasAnyRole('VIEWER','EDITOR','ADMIN')")
  public PageResponse<SurveyResponse> search(
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size,
      @RequestParam(defaultValue = "title,asc") String sort) {
    return PageResponse.from(surveys.search(q, pageableFactory.surveys(page, size, sort)));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasAnyRole('VIEWER','EDITOR','ADMIN')")
  public SurveyResponse get(@PathVariable UUID id) {
    return surveys.get(id);
  }

  @PostMapping
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public ResponseEntity<SurveyResponse> create(@Valid @RequestBody SurveyRequest request) {
    return ResponseEntity.status(201).body(surveys.create(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public SurveyResponse update(@PathVariable UUID id, @Valid @RequestBody SurveyRequest request) {
    return surveys.update(id, request);
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public SurveyResponse archive(@PathVariable UUID id) {
    return surveys.archive(id);
  }

  @PostMapping("/{id}/restore")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public SurveyResponse restore(@PathVariable UUID id) {
    return surveys.restore(id);
  }

  @DeleteMapping("/{id}/permanent")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<Void> permanentDelete(
      @PathVariable UUID id,
      @RequestHeader(name = "X-Confirm-Delete", required = false) String confirmation) {
    surveys.permanentDelete(id, confirmation);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/bulk")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public BulkResult bulk(@Valid @RequestBody BulkRequest request) {
    return surveys.bulk(request);
  }

  @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public ImportPreview previewImport(
      @RequestPart("file") MultipartFile file,
      @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
    return csv.preview(file, mode);
  }

  @PostMapping(value = "/import/apply", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public ImportResult applyImport(
      @RequestPart("file") MultipartFile file,
      @RequestParam(defaultValue = "CREATE_ONLY") ImportMode mode) {
    return csv.apply(file, mode);
  }

  @GetMapping(value = "/export", produces = "text/csv;charset=UTF-8")
  @PreAuthorize("hasAnyRole('EDITOR','ADMIN')")
  public void export(@RequestParam(defaultValue = "") String q, HttpServletResponse response)
      throws IOException {
    String filename = "surveys-" + LocalDate.now() + ".csv";
    response.setContentType("text/csv;charset=UTF-8");
    response.setHeader(
        HttpHeaders.CONTENT_DISPOSITION,
        "attachment; filename*=UTF-8''"
            + URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20"));
    csv.export(q, response.getOutputStream());
  }
}
