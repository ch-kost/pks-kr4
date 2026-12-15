package survey.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** DTO-контракты категорий опросов. */
public final class CategoryDtos {
  private CategoryDtos() {}

  public record CategoryRequest(
      @NotBlank @Size(max = 50) String code,
      @Size(max = 200) String name,
      @Min(2000) @Max(2100) Integer campaignYear,
      Boolean active,
      Long version) {}

  public record CategoryResponse(
      UUID id,
      String code,
      String name,
      Integer campaignYear,
      boolean active,
      Instant createdAt,
      Instant updatedAt,
      long version) {}
}
