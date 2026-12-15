package ru.mirea.surveys.android.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SurveyModels {
    private SurveyModels() {}

    public enum Status { DRAFT, ACTIVE, CLOSED }
    public enum Role { VIEWER, EDITOR, ADMIN }
    public enum BulkAction { ARCHIVE, RESTORE, SET_STATUS, ADD_TAG, REMOVE_TAG }
    public enum ImportMode { CREATE_ONLY, UPSERT_BY_EXTERNAL_ID }

    public record Login(String email, String password, String clientType) {}
    public record Refresh(String refreshToken) {}
    public record ChangePassword(String currentPassword, String newPassword) {}
    public record InitialPassword(String newPassword) {}
    public record User(String id, String email, String displayName, Set<Role> roles,
                       boolean passwordChangeRequired) {
        public boolean admin() { return roles.contains(Role.ADMIN); }
        public boolean editor() { return admin() || roles.contains(Role.EDITOR); }
    }
    public record Tokens(String accessToken, String refreshToken, User user) {}

    public record Page<T>(List<T> content, int page, int totalPages, long totalElements,
                          boolean first, boolean last) {}
    public record Survey(String id, String externalId, String title, String description,
                         String categoryId, String categoryCode, Status status,
                         BigDecimal responseTarget, boolean anonymous, String readinessLevel,
                         boolean archived, Set<String> tags, long version) {}
    public record SurveyForm(String externalId, String title, String description,
                             String categoryId, Status status, BigDecimal responseTarget,
                             boolean anonymous, Set<String> tags, Long version,
                             List<QuestionDraft> questions) {}
    public record QuestionDraft(String text, List<String> options) {}
    public record Question(long id, String text, List<Option> options) {}
    public record Option(long id, String text) {}
    public record SurveyResult(long questionId, String question, String option, long answers) {}
    public record Answer(long questionId, long optionId) {}
    public record Category(String id, String code, String name, Integer campaignYear,
                           boolean active, long version) {}
    public record CategoryForm(String code, String name, Integer campaignYear,
                               boolean active, Long version) {}
    public record Note(String id, String authorId, String authorName, String body,
                       boolean pinned, String createdAt, String updatedAt, long version) {}
    public record NoteForm(String body, boolean pinned, Long version) {}
    public record Count(String name, long count) {}
    public record Analytics(long total, long active, long archived, long anonymousCount,
                            BigDecimal responseTarget, List<Count> byGroup, List<Count> byStatus,
                            List<Count> byReadiness) {}
    public record BulkForm(Set<String> ids, BulkAction action, Status status, String tag) {}
    public record BulkResult(int requested, int succeeded, List<BulkFailure> failures) {}
    public record BulkFailure(String id, String message) {}
    public record RowIssue(long row, String field, String message) {}
    public record Preview(int totalRows, int validRows, int invalidRows, List<RowIssue> issues) {}
    public record ImportResult(int totalRows, int created, int updated, int skipped,
                               List<RowIssue> issues) {}
    public record Account(String id, String email, String displayName, boolean enabled,
                          boolean passwordChangeRequired, Set<Role> roles, long version) {}
    public record CreateAccount(String email, String displayName, String temporaryPassword,
                                Set<Role> roles) {}
    public record UpdateAccount(String email, String displayName, boolean enabled,
                                Set<Role> roles, long version) {}
    public record ResetPassword(String temporaryPassword) {}
    public record Audit(String actorEmail, String eventType, String entityType, String entityId,
                        String summary, String correlationId, String occurredAt) {}
    public record ApiError(String code, String message, Map<String, String> validationErrors) {}
}
