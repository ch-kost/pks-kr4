package ru.mirea.surveys.android.net;

import java.util.List;

import okhttp3.MultipartBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.*;
import ru.mirea.surveys.android.model.SurveyModels.*;

public interface SurveyApi {
    @POST("auth/login") Call<Tokens> login(@Body Login body);
    @POST("auth/refresh") Call<Tokens> refresh(@Body Refresh body);
    @POST("auth/logout") Call<Void> logout(@Body Refresh body);
    @GET("auth/me") Call<User> me();
    @POST("auth/change-password") Call<Void> changePassword(@Body ChangePassword body);
    @POST("auth/change-initial-password") Call<Void> changeInitialPassword(@Body InitialPassword body);

    @GET("analytics/summary") Call<Analytics> analytics();
    @GET("surveys") Call<Page<Survey>> surveys(@Query("q") String query, @Query("page") int page,
        @Query("size") int size, @Query("sort") String sort);
    @GET("surveys/{id}") Call<Survey> survey(@Path("id") String id);
    @POST("surveys") Call<Survey> createSurvey(@Body SurveyForm body);
    @PUT("surveys/{id}") Call<Survey> updateSurvey(@Path("id") String id, @Body SurveyForm body);
    @DELETE("surveys/{id}") Call<Survey> archive(@Path("id") String id);
    @POST("surveys/{id}/restore") Call<Survey> restore(@Path("id") String id);
    @Headers("X-Confirm-Delete: PERMANENTLY_DELETE")
    @DELETE("surveys/{id}/permanent") Call<Void> deleteSurvey(@Path("id") String id);
    @POST("surveys/bulk") Call<BulkResult> bulk(@Body BulkForm body);
    @Multipart @POST("surveys/import/preview")
    Call<Preview> preview(@Part MultipartBody.Part file, @Query("mode") ImportMode mode);
    @Multipart @POST("surveys/import/apply")
    Call<ImportResult> apply(@Part MultipartBody.Part file, @Query("mode") ImportMode mode);
    @Streaming @GET("surveys/export") Call<ResponseBody> export(@Query("q") String query);
    @GET("surveys/{id}/questions") Call<List<Question>> questions(@Path("id") String id);
    @POST("surveys/{id}/answers") Call<Void> submit(@Path("id") String id, @Body List<Answer> body);
    @GET("surveys/{id}/results") Call<List<SurveyResult>> results(@Path("id") String id);

    @GET("categories") Call<List<Category>> categories(@Query("activeOnly") boolean activeOnly);
    @POST("categories") Call<Category> createCategory(@Body CategoryForm body);
    @PUT("categories/{id}") Call<Category> updateCategory(@Path("id") String id, @Body CategoryForm body);
    @PATCH("categories/{id}/active") Call<Category> categoryActive(@Path("id") String id,
        @Query("active") boolean active, @Query("version") long version);

    @GET("surveys/{id}/notes") Call<List<Note>> notes(@Path("id") String id);
    @POST("surveys/{id}/notes") Call<Note> createNote(@Path("id") String id, @Body NoteForm body);
    @PUT("surveys/{id}/notes/{note}") Call<Note> updateNote(@Path("id") String id,
        @Path("note") String note, @Body NoteForm body);
    @DELETE("surveys/{id}/notes/{note}") Call<Void> deleteNote(@Path("id") String id,
        @Path("note") String note);

    @GET("admin/users") Call<Page<Account>> users(@Query("page") int page, @Query("size") int size);
    @POST("admin/users") Call<Account> createUser(@Body CreateAccount body);
    @PUT("admin/users/{id}") Call<Account> updateUser(@Path("id") String id, @Body UpdateAccount body);
    @POST("admin/users/{id}/reset-password") Call<Void> resetPassword(@Path("id") String id,
        @Body ResetPassword body);
    @GET("admin/audit") Call<Page<Audit>> audit(@Query("q") String query, @Query("page") int page,
        @Query("size") int size);
}
